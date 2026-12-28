package de.metas.connecttransport.portal;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.ImmutableSetMultimap;
import com.google.common.collect.Multimaps;
import de.metas.attachments.AttachmentEntry;
import de.metas.attachments.AttachmentEntryService;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.service.IBPartnerBL;
import de.metas.common.util.time.SystemTime;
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
import de.metas.deliveryplanning.DeliveryPlanningId;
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
 * The portal lookup of the customer's sales orders (AC28): by the metasfresh order no., by the customer's own references ({@code C_Order.POReference}, the
 * customer order reference, or {@code C_Order.ExternalId}, the supplier order reference from the order candidate's {@code externalHeaderId}) or by a
 * stop key ({@code ORDER_KEY}), every stop of each completed, closed or reactivated order with the order's products on it, the status, tour, times and result
 * Connect-Transport reported, the delivery note, and the proof-of-delivery PDF of a stop.
 * <ul>
 * <li>The current stops of an order are those of its active outgoing delivery plannings: one per stop key and run date, so a remainder that went out on a
 * later stop is a second stop. The plannings that are on no stop now (never sent, or back after a red stop until the next run) are one entry without a key.</li>
 * <li>A stop the order left (the key under which a planning went out in a final send that reached Connect-Transport, {@code CT_Send_Planning}, and that it
 * does not carry any more) is a past stop if it was driven: it has a delivery note or a PDF, or the day of its tour is over (night tour: the run date; day
 * tour: the delivery date). Not delivered there (red stop, cancelled
 * tour, or re-entered at night), it is listed with status {@link JsonCTPortalStopStatus#FAILED}, the delivery note of its result and the time of that result
 * (none if the result had no text: the code of a red stop without a note is not kept once the order is sent again). A key left before its tour day (a
 * re-upload with another key, a release by the back office) is not listed until that day is over; after it, nothing tells it apart from a stop that was
 * driven without a result, so it is listed then. The key of a listed past stop still finds the order and its PDF.</li>
 * <li>The status, tour and times of a current stop are those of its plannings that Connect-Transport reported last ({@code CT_LastEventAt}). A result is shown
 * only for a delivered or cancelled stop: a re-sent planning keeps the columns of its old red result.</li>
 * <li>The delivery note and the PDF are the stop's attachments ({@link CTPodAttachments}), the youngest of each.</li>
 * <li>Only orders and plannings of the client of the logged-in API user; reading only.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class CTPortalLookupService
{
	private static final Pattern SIDE_PREFIX = Pattern.compile("^[AZ]_(.*)$", Pattern.CASE_INSENSITIVE);

	private final IProductBL productBL = Services.get(IProductBL.class);
	private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	private final IBPartnerBL bpartnerBL = Services.get(IBPartnerBL.class);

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
		return toResponse(portalRepository.getSalesOrdersByCustomerReference(customerReference));
	}

	/** @param orderKey the stop key, with or without the {@code A_}/{@code Z_} prefix of the files, in any case; also the key of a stop the order left */
	@NonNull
	public JsonCTPortalLookupResponse getByOrderKey(@NonNull final String orderKey)
	{
		return toResponse(portalRepository.getSalesOrdersByIds(CTPortalRepository.getOrderIds(getPlanningsOfStop(orderKey))));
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
		final StopEntries entries = StopEntries.of(getPlanningsOfStop(orderKey), stopAttachments);
		return entries.youngest(stopKey, CTPodAttachments.DOC_POD)
				.map(entry -> new ProofOfDelivery(entry.getFilename(), attachmentEntryService.retrieveData(entry.getId())));
	}

	@Value
	public static class ProofOfDelivery
	{
		@NonNull String fileName;
		@NonNull byte[] content;
	}

	/** @return the plannings on the stop now and those that went out under its key in a final send and left it since */
	private List<I_M_Delivery_Planning> getPlanningsOfStop(final String orderKey)
	{
		final String stopKey = toStopKeyOrNull(orderKey);
		final CTStopKey.Parts parts = CTStopKey.parse(stopKey).orElse(null);
		if (parts == null)
		{
			return ImmutableList.of();
		}
		final Map<Integer, I_M_Delivery_Planning> plannings = new LinkedHashMap<>();
		portalRepository.getPlanningsOfStop(parts.getRunDate(), stopKey).forEach(planning -> plannings.put(planning.getM_Delivery_Planning_ID(), planning));
		portalRepository.getPlanningsByIds(portalRepository.getPlanningIdsFinallySentAs(stopKey)).forEach(planning -> plannings.putIfAbsent(planning.getM_Delivery_Planning_ID(), planning));
		return ImmutableList.copyOf(plannings.values());
	}

	@Nullable
	private static String toStopKeyOrNull(@Nullable final String orderKey)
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
		final ImmutableSetMultimap<DeliveryPlanningId, CTPortalRepository.SentStop> sentStops = portalRepository.getFinallySentStops(planningsByOrderId.values().stream()
				.map(planning -> DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID()))
				.collect(ImmutableSet.toImmutableSet()));

		final JsonCTPortalLookupResponse.JsonCTPortalLookupResponseBuilder response = JsonCTPortalLookupResponse.builder();
		for (final I_C_Order order : orders)
		{
			final List<I_M_Delivery_Planning> plannings = planningsByOrderId.get(OrderId.ofRepoId(order.getC_Order_ID()));
			response.order(JsonCTPortalOrder.builder()
					.documentNo(order.getDocumentNo())
					.poReference(StringUtils.trimBlankToNull(order.getPOReference()))
					.externalId(StringUtils.trimBlankToNull(order.getExternalId()))
					.bpartnerNo(bpartnerBL.getBPartnerValue(BPartnerId.ofRepoId(order.getC_BPartner_ID())))
					.stops(toStops(plannings, StopEntries.of(plannings, stopAttachments), sentStops, toursById))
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

	/** the current and past stops in the order of their run date and key, then the entry of the plannings on no stop */
	private ImmutableList<JsonCTPortalStop> toStops(
			final List<I_M_Delivery_Planning> plannings,
			final StopEntries entries,
			final ImmutableSetMultimap<DeliveryPlanningId, CTPortalRepository.SentStop> sentStops,
			final Map<CTTourId, I_CT_Tour> toursById)
	{
		final Map<String, List<I_M_Delivery_Planning>> currentStops = new LinkedHashMap<>();
		final ImmutableList.Builder<I_M_Delivery_Planning> onNoStop = ImmutableList.builder();
		for (final I_M_Delivery_Planning planning : plannings)
		{
			final String stopKey = StringUtils.trimBlankToNull(planning.getCT_StopKey());
			if (stopKey != null && planning.getCT_RunDate() != null)
			{
				currentStops.computeIfAbsent(stopKey.toUpperCase(Locale.ROOT), key -> new ArrayList<>()).add(planning);
			}
			else if (!planning.isClosed())
			{
				onNoStop.add(planning);
			}
		}

		final Map<String, List<I_M_Delivery_Planning>> pastStops = new LinkedHashMap<>();
		final Map<String, String> pastStopKeysAsSent = new LinkedHashMap<>();
		for (final I_M_Delivery_Planning planning : plannings)
		{
			for (final CTPortalRepository.SentStop sentStop : sentStops.get(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID())))
			{
				final String sentKey = sentStop.getStopKey();
				final String upperKey = sentKey.toUpperCase(Locale.ROOT);
				if (!currentStops.containsKey(upperKey) && wasDriven(sentStop, entries))
				{
					pastStops.computeIfAbsent(upperKey, key -> new ArrayList<>()).add(planning);
					pastStopKeysAsSent.putIfAbsent(upperKey, sentKey);
				}
			}
		}

		final List<JsonCTPortalStop> stops = new ArrayList<>();
		currentStops.values().forEach(stopPlannings -> stops.add(toCurrentStop(stopPlannings, entries, toursById)));
		pastStops.forEach((upperKey, stopPlannings) -> stops.add(toPastStop(pastStopKeysAsSent.get(upperKey), stopPlannings, entries)));
		stops.sort(Comparator.comparing(JsonCTPortalStop::getRunDate, Comparator.nullsLast(Comparator.naturalOrder()))
				.thenComparing(JsonCTPortalStop::getOrderKey, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));

		final List<I_M_Delivery_Planning> withoutStop = onNoStop.build();
		if (!withoutStop.isEmpty())
		{
			stops.add(toEntryWithoutStop(withoutStop));
		}
		return ImmutableList.copyOf(stops);
	}

	/** a stop that the order left counts as a delivery of the order only if it was driven: it has a delivery note or a PDF, or the day of its tour is over */
	private static boolean wasDriven(final CTPortalRepository.SentStop sentStop, final StopEntries entries)
	{
		return entries.youngest(sentStop.getStopKey(), CTPodAttachments.DOC_NOTE).isPresent()
				|| entries.youngest(sentStop.getStopKey(), CTPodAttachments.DOC_POD).isPresent()
				|| sentStop.getTourDay().isBefore(SystemTime.asLocalDate());
	}

	private JsonCTPortalStop toCurrentStop(final List<I_M_Delivery_Planning> plannings, final StopEntries entries, final Map<CTTourId, I_CT_Tour> toursById)
	{
		final I_M_Delivery_Planning reported = getLastReported(plannings);
		final String stopKey = reported.getCT_StopKey().trim();
		final CTPlanningStatus status = CTPlanningStatus.ofNullableCode(StringUtils.trimBlankToNull(reported.getCT_Status()));
		final boolean hasResult = status == CTPlanningStatus.DELIVERED || status == CTPlanningStatus.FAILED;
		final I_CT_Tour tour = toursById.get(CTTourId.ofRepoIdOrNull(reported.getCT_Tour_ID()));

		final JsonCTPortalStop.JsonCTPortalStopBuilder stop = JsonCTPortalStop.builder()
				.orderKey(stopKey)
				.runDate(TimeUtil.asLocalDate(reported.getCT_RunDate()))
				.deliveryDate(TimeUtil.asLocalDate(reported.getCT_DeliveryDate()))
				.status(status != null ? JsonCTPortalStopStatus.of(status) : null)
				.tourRef(tour != null ? tour.getTourRef() : null)
				.stopNo(reported.getCT_StopSeqNo() > 0 ? reported.getCT_StopSeqNo() : null)
				.expectedArrival(toInstant(reported.getCT_ETA_Arrived()))
				.expectedDone(toInstant(reported.getCT_ETA_Done()))
				.deliveryNote(entries.readText(stopKey, CTPodAttachments.DOC_NOTE, attachmentEntryService))
				.proofOfDeliveryAvailable(entries.youngest(stopKey, CTPodAttachments.DOC_POD).isPresent())
				.products(toProducts(plannings));
		if (hasResult)
		{
			withResult(stop, reported);
		}
		return stop.build();
	}

	/** a stop the plannings left: not delivered there; its result is the one of its delivery note */
	private JsonCTPortalStop toPastStop(final String stopKey, final List<I_M_Delivery_Planning> plannings, final StopEntries entries)
	{
		final Optional<AttachmentEntry> note = entries.youngest(stopKey, CTPodAttachments.DOC_NOTE);
		return JsonCTPortalStop.builder()
				.orderKey(stopKey)
				.runDate(CTStopKey.parse(stopKey).map(CTStopKey.Parts::getRunDate).orElse(null))
				.status(JsonCTPortalStopStatus.FAILED)
				.resultAt(note.map(entry -> entry.getTags().getTagValueOrNull(CTPodAttachments.TAG_EVENT))
						.map(StringUtils::trimBlankToNull)
						.map(millis -> Instant.ofEpochMilli(Long.parseLong(millis)))
						.orElse(null))
				.deliveryNote(entries.readText(stopKey, CTPodAttachments.DOC_NOTE, attachmentEntryService))
				.proofOfDeliveryAvailable(entries.youngest(stopKey, CTPodAttachments.DOC_POD).isPresent())
				.products(toProducts(plannings))
				.build();
	}

	/** the plannings on no stop: the result they still carry is the one of the red stop they came back from */
	private JsonCTPortalStop toEntryWithoutStop(final List<I_M_Delivery_Planning> plannings)
	{
		final I_M_Delivery_Planning reported = getLastReported(plannings);
		final CTPlanningStatus status = CTPlanningStatus.ofNullableCode(StringUtils.trimBlankToNull(reported.getCT_Status()));
		final JsonCTPortalStop.JsonCTPortalStopBuilder stop = JsonCTPortalStop.builder()
				.status(status != null ? JsonCTPortalStopStatus.of(status) : null)
				.products(toProducts(plannings));
		if (reported.getCT_ResultAt() != null || reported.getCT_ResultCode() > 0)
		{
			withResult(stop, reported);
		}
		return stop.build();
	}

	private static void withResult(final JsonCTPortalStop.JsonCTPortalStopBuilder stop, final I_M_Delivery_Planning reported)
	{
		final int resultCode = reported.getCT_ResultCode();
		final CTResultCode knownResultCode = CTResultCode.ofCodeOrNull(resultCode);
		stop.resultCode(resultCode)
				.resultCodeText(knownResultCode != null ? knownResultCode.getDetail() : null)
				.resultAt(toInstant(reported.getCT_ResultAt()));
	}

	private static I_M_Delivery_Planning getLastReported(final List<I_M_Delivery_Planning> plannings)
	{
		return plannings.stream()
				.max(Comparator.comparing((I_M_Delivery_Planning planning) -> Optional.ofNullable(planning.getCT_LastEventAt()).map(Timestamp::getTime).orElse(Long.MIN_VALUE))
						.thenComparing(I_M_Delivery_Planning::getM_Delivery_Planning_ID, Comparator.reverseOrder()))
				.orElseThrow(() -> new IllegalStateException("a stop has a planning"));
	}

	/** one line per product and unit, the planned quantities of its plannings added up, in the order of the plannings */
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

	/** the stop attachments of plannings, loaded with one query per planning */
	@Value
	private static class StopEntries
	{
		@NonNull ImmutableListMultimap<Integer, AttachmentEntry> entriesByPlanningId;

		static StopEntries of(final List<I_M_Delivery_Planning> plannings, final CTPodAttachments stopAttachments)
		{
			final ImmutableListMultimap.Builder<Integer, AttachmentEntry> entries = ImmutableListMultimap.builder();
			plannings.forEach(planning -> entries.putAll(planning.getM_Delivery_Planning_ID(), stopAttachments.getAllStopEntries(planning)));
			return new StopEntries(entries.build());
		}

		Optional<AttachmentEntry> youngest(final String stopKey, final String docKind)
		{
			return CTPodAttachments.youngestOf(entriesByPlanningId.values(), stopKey, docKind);
		}

		@Nullable
		String readText(final String stopKey, final String docKind, final AttachmentEntryService attachmentEntryService)
		{
			return youngest(stopKey, docKind)
					.map(entry -> new String(attachmentEntryService.retrieveData(entry.getId()), StandardCharsets.UTF_8))
					.orElse(null);
		}
	}

	@Nullable
	private static Instant toInstant(@Nullable final Timestamp timestamp)
	{
		return timestamp != null ? timestamp.toInstant() : null;
	}
}
