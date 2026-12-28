package de.metas.connecttransport.portal;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Multimaps;
import de.metas.attachments.AttachmentEntry;
import de.metas.attachments.AttachmentEntryService;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.connecttransport.rest.JsonCTPortalLookupResponse;
import de.metas.connecttransport.rest.JsonCTPortalOrder;
import de.metas.connecttransport.rest.JsonCTPortalProduct;
import de.metas.connecttransport.rest.JsonCTPortalStop;
import de.metas.connecttransport.rest.JsonCTPortalStopStatus;
import de.metas.connecttransport.result.CTPodAttachments;
import de.metas.connecttransport.result.CTResultCode;
import de.metas.connecttransport.send.CTPlanningStatus;
import de.metas.connecttransport.send.CTStopKey;
import de.metas.connecttransport.tour.CTTourId;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.order.OrderId;
import de.metas.product.IProductBL;
import de.metas.product.ProductId;
import de.metas.uom.IUOMDAO;
import de.metas.uom.UomId;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The portal lookup of the customer's sales orders (AC28): by the metasfresh order no., by the customer's own reference ({@code C_Order.POReference}) or by a
 * stop key ({@code ORDER_KEY}), every stop of each order with the order's products on it, the status, tour, times and result Connect-Transport reported, the
 * delivery note, and the proof-of-delivery PDF of a stop.
 * <ul>
 * <li>The stops of an order are those of its active outgoing delivery plannings: one per stop key and run date, so a remainder that went out on a later stop
 * is a second stop. The plannings that are on no stop now (never sent, or back after a red stop until the next run) are one entry without a key.</li>
 * <li>The status, tour and times of a stop are those of its plannings that Connect-Transport reported last ({@code CT_LastEventAt}).</li>
 * <li>The delivery note and the PDF are the stop's attachments ({@link CTPodAttachments}), the youngest of each.</li>
 * <li>Only sales orders of the client of the logged-in API user; reading only.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class CTPortalLookupService
{
	private static final Pattern SIDE_PREFIX = Pattern.compile("^[AZ]_(.*)$", Pattern.CASE_INSENSITIVE);

	private final IProductBL productBL = Services.get(IProductBL.class);
	private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);

	@NonNull private final CTPortalRepository portalRepository;
	@NonNull private final CTPodAttachments stopAttachments;
	@NonNull private final AttachmentEntryService attachmentEntryService;
	@NonNull private final CTTourRepository tourRepository;

	@NonNull
	public JsonCTPortalLookupResponse getByDocumentNo(@NonNull final String documentNo)
	{
		return toResponse(portalRepository.getSalesOrdersByDocumentNo(documentNo));
	}

	@NonNull
	public JsonCTPortalLookupResponse getByCustomerReference(@NonNull final String customerReference)
	{
		return toResponse(portalRepository.getSalesOrdersByPOReference(customerReference));
	}

	/** @param orderKey the stop key, with or without the {@code A_}/{@code Z_} prefix of the files, in any case */
	@NonNull
	public JsonCTPortalLookupResponse getByOrderKey(@NonNull final String orderKey)
	{
		final List<I_M_Delivery_Planning> plannings = getPlanningsOfStop(orderKey);
		return toResponse(portalRepository.getSalesOrdersByIds(CTPortalRepository.getOrderIds(plannings)));
	}

	/** @return the youngest proof-of-delivery PDF of the stop, if one was received */
	@NonNull
	public Optional<ProofOfDelivery> getProofOfDelivery(@NonNull final String orderKey)
	{
		final String stopKey = toStopKeyOrNull(orderKey);
		if (stopKey == null)
		{
			return Optional.empty();
		}
		return stopAttachments.getYoungestEntry(getPlanningsOfStop(orderKey), stopKey, CTPodAttachments.DOC_POD)
				.map(entry -> new ProofOfDelivery(entry.getFilename(), attachmentEntryService.retrieveData(entry.getId())));
	}

	@Value
	public static class ProofOfDelivery
	{
		@NonNull String fileName;
		@NonNull byte[] content;
	}

	private List<I_M_Delivery_Planning> getPlanningsOfStop(final String orderKey)
	{
		final String stopKey = toStopKeyOrNull(orderKey);
		final CTStopKey.Parts parts = CTStopKey.parse(stopKey).orElse(null);
		return parts != null ? portalRepository.getPlanningsOfStop(parts.getRunDate(), stopKey) : ImmutableList.of();
	}

	@Nullable
	private static String toStopKeyOrNull(final String orderKey)
	{
		final String trimmed = StringUtils.trimBlankToNull(orderKey);
		if (trimmed == null)
		{
			return null;
		}
		final Matcher matcher = SIDE_PREFIX.matcher(trimmed);
		return (matcher.matches() ? matcher.group(1) : trimmed).toUpperCase(Locale.ROOT);
	}

	private JsonCTPortalLookupResponse toResponse(final List<I_C_Order> orders)
	{
		final ImmutableListMultimap<OrderId, I_M_Delivery_Planning> planningsByOrderId = Multimaps.index(
				portalRepository.getOutgoingPlanningsByOrderIds(orders.stream().map(order -> OrderId.ofRepoId(order.getC_Order_ID())).collect(ImmutableList.toImmutableList())),
				planning -> OrderId.ofRepoId(planning.getC_Order_ID()));
		final ImmutableMap<CTTourId, I_CT_Tour> toursById = loadTours(planningsByOrderId.values());

		final JsonCTPortalLookupResponse.JsonCTPortalLookupResponseBuilder response = JsonCTPortalLookupResponse.builder();
		for (final I_C_Order order : orders)
		{
			response.order(JsonCTPortalOrder.builder()
					.documentNo(order.getDocumentNo())
					.poReference(StringUtils.trimBlankToNull(order.getPOReference()))
					.stops(toStops(planningsByOrderId.get(OrderId.ofRepoId(order.getC_Order_ID())), toursById))
					.build());
		}
		return response.build();
	}

	private ImmutableMap<CTTourId, I_CT_Tour> loadTours(final Collection<I_M_Delivery_Planning> plannings)
	{
		return tourRepository.getByIds(plannings.stream()
						.map(planning -> CTTourId.ofRepoIdOrNull(planning.getCT_Tour_ID()))
						.filter(Objects::nonNull)
						.collect(ImmutableSet.toImmutableSet()))
				.stream()
				.collect(ImmutableMap.toImmutableMap(tour -> CTTourId.ofRepoId(tour.getCT_Tour_ID()), Function.identity()));
	}

	/** the stops in the order of their run date and key, then the entry of the plannings on no stop */
	private ImmutableList<JsonCTPortalStop> toStops(final List<I_M_Delivery_Planning> plannings, final Map<CTTourId, I_CT_Tour> toursById)
	{
		final Map<StopId, List<I_M_Delivery_Planning>> byStop = new LinkedHashMap<>();
		final ImmutableList.Builder<I_M_Delivery_Planning> onNoStop = ImmutableList.builder();
		for (final I_M_Delivery_Planning planning : plannings)
		{
			final String stopKey = StringUtils.trimBlankToNull(planning.getCT_StopKey());
			final LocalDate runDate = TimeUtil.asLocalDate(planning.getCT_RunDate());
			if (stopKey != null && runDate != null)
			{
				byStop.computeIfAbsent(new StopId(runDate, stopKey.toUpperCase(Locale.ROOT)), key -> new ArrayList<>()).add(planning);
			}
			else if (!planning.isClosed())
			{
				onNoStop.add(planning);
			}
		}

		final ImmutableList.Builder<JsonCTPortalStop> stops = ImmutableList.builder();
		byStop.entrySet().stream()
				.sorted(Map.Entry.comparingByKey(Comparator.comparing(StopId::getRunDate).thenComparing(StopId::getStopKey)))
				.forEach(entry -> stops.add(toStop(entry.getKey().getStopKey(), entry.getValue(), toursById)));
		final List<I_M_Delivery_Planning> withoutStop = onNoStop.build();
		if (!withoutStop.isEmpty())
		{
			stops.add(toStop(null, withoutStop, toursById));
		}
		return stops.build();
	}

	@Value
	private static class StopId
	{
		@NonNull LocalDate runDate;
		@NonNull String stopKey;
	}

	private JsonCTPortalStop toStop(@Nullable final String stopKey, final List<I_M_Delivery_Planning> plannings, final Map<CTTourId, I_CT_Tour> toursById)
	{
		final I_M_Delivery_Planning reported = plannings.stream()
				.max(Comparator.comparing((I_M_Delivery_Planning planning) -> Optional.ofNullable(planning.getCT_LastEventAt()).map(Timestamp::getTime).orElse(Long.MIN_VALUE))
						.thenComparing(I_M_Delivery_Planning::getM_Delivery_Planning_ID, Comparator.reverseOrder()))
				.orElseThrow(() -> new IllegalStateException("a stop has a planning"));
		final CTPlanningStatus status = CTPlanningStatus.ofNullableCode(StringUtils.trimBlankToNull(reported.getCT_Status()));
		final I_CT_Tour tour = toursById.get(CTTourId.ofRepoIdOrNull(reported.getCT_Tour_ID()));
		final int resultCode = reported.getCT_ResultCode();
		final boolean hasResult = reported.getCT_ResultAt() != null || resultCode > 0;
		final CTResultCode knownResultCode = hasResult ? CTResultCode.ofCodeOrNull(resultCode) : null;

		return JsonCTPortalStop.builder()
				.orderKey(stopKey)
				.runDate(TimeUtil.asLocalDate(reported.getCT_RunDate()))
				.deliveryDate(TimeUtil.asLocalDate(reported.getCT_DeliveryDate()))
				.status(status != null ? JsonCTPortalStopStatus.of(status) : null)
				.tourRef(tour != null ? tour.getTourRef() : null)
				.stopNo(reported.getCT_StopSeqNo() > 0 ? reported.getCT_StopSeqNo() : null)
				.expectedArrival(toInstant(reported.getCT_ETA_Arrived()))
				.expectedDone(toInstant(reported.getCT_ETA_Done()))
				.resultCode(hasResult ? resultCode : null)
				.resultCodeText(knownResultCode != null ? knownResultCode.getDetail() : null)
				.resultAt(toInstant(reported.getCT_ResultAt()))
				.deliveryNote(stopKey != null ? getDeliveryNote(plannings, stopKey) : null)
				.proofOfDeliveryAvailable(stopKey != null && stopAttachments.getYoungestEntry(plannings, stopKey, CTPodAttachments.DOC_POD).isPresent())
				.products(toProducts(plannings))
				.build();
	}

	@Nullable
	private String getDeliveryNote(final List<I_M_Delivery_Planning> plannings, final String stopKey)
	{
		return stopAttachments.getYoungestEntry(plannings, stopKey, CTPodAttachments.DOC_NOTE)
				.map(AttachmentEntry::getId)
				.map(attachmentEntryService::retrieveData)
				.map(content -> new String(content, StandardCharsets.UTF_8))
				.orElse(null);
	}

	/** one line per product and unit, the quantities of its plannings added up, in the order of the plannings */
	private ImmutableList<JsonCTPortalProduct> toProducts(final List<I_M_Delivery_Planning> plannings)
	{
		final Map<ProductAndUom, BigDecimal> qtys = new LinkedHashMap<>();
		for (final I_M_Delivery_Planning planning : plannings)
		{
			final ProductId productId = ProductId.ofRepoIdOrNull(planning.getM_Product_ID());
			if (productId == null)
			{
				continue;
			}
			final UomId uomId = Optional.ofNullable(UomId.ofRepoIdOrNull(planning.getC_UOM_ID())).orElseGet(() -> productBL.getStockUOMId(productId));
			qtys.merge(new ProductAndUom(productId, uomId), planning.getPlannedLoadedQuantity(), BigDecimal::add);
		}
		return qtys.entrySet().stream()
				.map(entry -> JsonCTPortalProduct.builder()
						.productNo(productBL.getProductValue(entry.getKey().getProductId()))
						.qty(entry.getValue())
						.uomCode(uomDAO.getX12DE355ById(entry.getKey().getUomId()).getCode())
						.build())
				.collect(ImmutableList.toImmutableList());
	}

	@Value
	private static class ProductAndUom
	{
		@NonNull ProductId productId;
		@NonNull UomId uomId;
	}

	@Nullable
	private static Instant toInstant(@Nullable final Timestamp timestamp)
	{
		return timestamp != null ? timestamp.toInstant() : null;
	}
}
