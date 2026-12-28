package de.metas.connecttransport.label;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.Multimaps;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.connecttransport.model.I_CT_TourLabel;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTStopJsonMapper;
import de.metas.connecttransport.tour.CTTourId;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.document.sequence.IDocumentNoBuilderFactory;
import de.metas.handlingunits.model.I_M_Picking_Job_Step;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.util.Check;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Locator;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static org.adempiere.model.InterfaceWrapperHelper.load;

/**
 * Tour labels (AC27): one label per piece of a Connect-Transport stop. A piece keeps its label ID for good, so a reprint shows the same ID;
 * what the label shows is read anew at every print (the stop number as of the last tour assignment).
 */
@Service
@RequiredArgsConstructor
public class CTTourLabelService
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IDocumentNoBuilderFactory documentNoBuilderFactory = Services.get(IDocumentNoBuilderFactory.class);
	private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final CTTourLabelRepository labelRepository;
	@NonNull private final CTDeliveryPlanningRepository planningRepository;
	@NonNull private final CTTourRepository tourRepository;

	/**
	 * Creates the missing labels of the given plannings, one per piece of the planning's quantity; a second call creates none.
	 *
	 * @return the labels of the given plannings, in their order and by piece no.
	 */
	public List<I_CT_TourLabel> ensureLabels(@NonNull final Collection<I_M_Delivery_Planning> plannings)
	{
		final ImmutableListMultimap<Integer, I_CT_TourLabel> existing = Multimaps.index(
				labelRepository.getByPlanningIds(plannings.stream().map(I_M_Delivery_Planning::getM_Delivery_Planning_ID).collect(Collectors.toSet())),
				I_CT_TourLabel::getM_Delivery_Planning_ID);

		final ImmutableList.Builder<I_CT_TourLabel> result = ImmutableList.builder();
		for (final I_M_Delivery_Planning planning : plannings)
		{
			final Map<Integer, I_CT_TourLabel> byPieceNo = existing.get(planning.getM_Delivery_Planning_ID()).stream()
					.collect(Collectors.toMap(I_CT_TourLabel::getCT_PieceNo, label -> label));
			final int pieces = getPieces(planning);
			for (int pieceNo = 1; pieceNo <= pieces; pieceNo++)
			{
				final I_CT_TourLabel label = byPieceNo.get(pieceNo);
				result.add(label != null ? label : labelRepository.create(planning, pieceNo, newLabelId(planning)));
			}
		}
		return result.build();
	}

	/** One piece per unit of the planning's quantity (the quantity on the stop); a fraction counts as one piece. */
	private static int getPieces(@NonNull final I_M_Delivery_Planning planning)
	{
		final BigDecimal qty = planning.getPlannedLoadedQuantity();
		return qty != null && qty.signum() > 0 ? qty.setScale(0, RoundingMode.CEILING).intValueExact() : 0;
	}

	/** 4.000 → 4, 40 → 40 (not 4E+1) */
	private static BigDecimal toPlainQty(@NonNull final BigDecimal qty)
	{
		final BigDecimal stripped = qty.stripTrailingZeros();
		return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
	}

	private String newLabelId(@NonNull final I_M_Delivery_Planning planning)
	{
		final String labelId = documentNoBuilderFactory.forTableName(I_CT_TourLabel.Table_Name, planning.getAD_Client_ID(), planning.getAD_Org_ID())
				.setFailOnError(true)
				.build();
		if (Check.isBlank(labelId))
		{
			throw new AdempiereException("No label ID: the document sequence DocumentNo_" + I_CT_TourLabel.Table_Name + " gave none");
		}
		return labelId;
	}

	/**
	 * @return what each label shows at a print at {@code printTime}, in print order: by stop, position and piece
	 */
	public List<CTTourLabelData> getPrintData(@NonNull final List<I_CT_TourLabel> labels, @NonNull final Instant printTime)
	{
		final Map<Integer, I_M_Delivery_Planning> planningsById = new HashMap<>();
		planningRepository.getByIds(labels.stream()
						.map(label -> DeliveryPlanningId.ofRepoId(label.getM_Delivery_Planning_ID()))
						.collect(Collectors.toSet()))
				.forEach(planning -> planningsById.put(planning.getM_Delivery_Planning_ID(), planning));

		final StopContext stops = new StopContext();
		final ArrayList<CTTourLabelData> result = new ArrayList<>(labels.size());
		for (final I_CT_TourLabel label : labels)
		{
			final I_M_Delivery_Planning planning = Check.assumeNotNull(planningsById.get(label.getM_Delivery_Planning_ID()), "planning of {}", label);
			result.add(toPrintData(label, planning, stops, printTime));
		}
		result.sort(Comparator.comparing(CTTourLabelData::getTourRef)
				.thenComparingInt(CTTourLabelData::getStopNo)
				.thenComparingInt(CTTourLabelData::getPositionNo)
				.thenComparingInt(CTTourLabelData::getPieceNo));
		return ImmutableList.copyOf(result);
	}

	private CTTourLabelData toPrintData(
			@NonNull final I_CT_TourLabel label,
			@NonNull final I_M_Delivery_Planning planning,
			@NonNull final StopContext stops,
			@NonNull final Instant printTime)
	{
		final I_CT_Tour tour = tourRepository.getById(CTTourId.ofRepoId(planning.getCT_Tour_ID()));
		final I_C_OrderLine orderLine = load(planning.getC_OrderLine_ID(), I_C_OrderLine.class);
		final I_C_BPartner customer = load(planning.getC_BPartner_ID(), I_C_BPartner.class);
		final I_C_BPartner_Location shipTo = load(planning.getC_BPartner_Location_ID(), I_C_BPartner_Location.class);

		return CTTourLabelData.builder()
				.labelId(label.getDocumentNo())
				.tourRef(tour.getTourRef())
				.stopNo(planning.getCT_StopSeqNo() * 10)
				.positionNo(stops.getPositionNo(planning))
				.pieceNo(label.getCT_PieceNo())
				.storagePlace(getStoragePlace(planning, label.getCT_PieceNo()))
				.customerNo(customer.getValue())
				.customerName(getCustomerName(shipTo, customer))
				.deliveryAddress(StringUtils.trimBlankToNull(shipTo.getAddress()))
				.orderNo(planning.getOrderDocumentNo())
				.productNo(planning.getProductValue())
				.productName(planning.getProductName())
				.qty(toPlainQty(planning.getPlannedLoadedQuantity()))
				.commission(StringUtils.trimBlankToNull(InterfaceWrapperHelper.getValueOrNull(orderLine, CTStopJsonMapper.COLUMNNAME_C_OrderLine_EndCustomerReference)))
				.tourType(planning.getCT_TourType())
				.printedAt(LocalDateTime.ofInstant(printTime, orgDAO.getTimeZone(OrgId.ofRepoIdOrAny(planning.getAD_Org_ID()))))
				.build();
	}

	/**
	 * The value of the locator the piece is picked from: the picking job steps of the planning's schedule, in their order, each covering its
	 * quantity to pick; {@code null} if no step covers the piece (no picking job yet).
	 */
	@Nullable
	private String getStoragePlace(@NonNull final I_M_Delivery_Planning planning, final int pieceNo)
	{
		final List<I_M_Picking_Job_Step> steps = queryBL.createQueryBuilder(I_M_Picking_Job_Step.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Picking_Job_Step.COLUMNNAME_M_ShipmentSchedule_ID, planning.getM_ShipmentSchedule_ID())
				.orderBy(I_M_Picking_Job_Step.COLUMNNAME_M_Picking_Job_Step_ID)
				.create()
				.list(I_M_Picking_Job_Step.class);
		BigDecimal covered = BigDecimal.ZERO;
		for (final I_M_Picking_Job_Step step : steps)
		{
			covered = covered.add(step.getQtyToPick());
			if (covered.compareTo(BigDecimal.valueOf(pieceNo)) >= 0)
			{
				return step.getPickFrom_Locator_ID() > 0 ? load(step.getPickFrom_Locator_ID(), I_M_Locator.class).getValue() : null;
			}
		}
		return null;
	}

	/** As {@code Z_NAME} of the Connect-Transport file: the location's business partner name, else the partner's name. */
	@Nullable
	private static String getCustomerName(@NonNull final I_C_BPartner_Location shipTo, @NonNull final I_C_BPartner customer)
	{
		final String locationName = StringUtils.trimBlankToNull(shipTo.getBPartnerName());
		return locationName != null ? locationName : customer.getName();
	}

	/** The position numbers of the stops met while building the labels: 1, 2 … per order line of the stop, by order no. and line no. */
	private final class StopContext
	{
		private final Map<String, Map<Integer, Integer>> positionNoByPlanningIdByStop = new LinkedHashMap<>();

		int getPositionNo(@NonNull final I_M_Delivery_Planning planning)
		{
			final String stopKey = Check.assumeNotEmpty(planning.getCT_StopKey(), "planning {} has a stop key", planning.getM_Delivery_Planning_ID());
			final Map<Integer, Integer> positions = positionNoByPlanningIdByStop.computeIfAbsent(
					TimeUtil.asLocalDate(planning.getCT_RunDate()) + "/" + stopKey.toUpperCase(),
					ignored -> computePositions(planning, stopKey));
			return Objects.requireNonNull(positions.get(planning.getM_Delivery_Planning_ID()), "planning is a position of its stop");
		}

		private Map<Integer, Integer> computePositions(@NonNull final I_M_Delivery_Planning planning, @NonNull final String stopKey)
		{
			final List<I_M_Delivery_Planning> stopPlannings = planningRepository.getByStopKey(TimeUtil.asLocalDate(planning.getCT_RunDate()), stopKey);
			final Set<Integer> orderLineIds = stopPlannings.stream().map(I_M_Delivery_Planning::getC_OrderLine_ID).collect(Collectors.toSet());
			final Map<Integer, Integer> lineNoByOrderLineId = new HashMap<>();
			if (!orderLineIds.isEmpty())
			{
				queryBL.createQueryBuilder(I_C_OrderLine.class)
						.addInArrayFilter(I_C_OrderLine.COLUMNNAME_C_OrderLine_ID, orderLineIds)
						.create()
						.list(I_C_OrderLine.class)
						.forEach(orderLine -> lineNoByOrderLineId.put(orderLine.getC_OrderLine_ID(), orderLine.getLine()));
			}

			final Map<Integer, Integer> positions = new HashMap<>();
			int positionNo = 0;
			for (final I_M_Delivery_Planning stopPlanning : stopPlannings.stream()
					.filter(stopPlanning -> getPieces(stopPlanning) > 0)
					.sorted(Comparator.comparing((I_M_Delivery_Planning p) -> Objects.toString(p.getOrderDocumentNo(), ""))
							.thenComparingInt(p -> lineNoByOrderLineId.getOrDefault(p.getC_OrderLine_ID(), 0))
							.thenComparingInt(I_M_Delivery_Planning::getM_Delivery_Planning_ID))
					.collect(Collectors.toList()))
			{
				positions.put(stopPlanning.getM_Delivery_Planning_ID(), ++positionNo);
			}
			return positions;
		}
	}
}
