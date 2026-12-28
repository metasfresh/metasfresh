package de.metas.connecttransport.label;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.connecttransport.model.I_CT_TourLabel;
import de.metas.connecttransport.send.CTStopJsonMapper;
import de.metas.document.sequence.IDocumentNoBuilderFactory;
import de.metas.handlingunits.model.I_M_Picking_Job;
import de.metas.handlingunits.model.I_M_Picking_Job_Line;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.wrapper.POJOWrapper;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Product;
import org.mockito.Mockito;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;

/** Master data and plannings of Connect-Transport stops for the tour label tests (call after {@code AdempiereTestHelper.get().init()}). */
final class CTTourLabelTestData
{
	static final LocalDate RUN_DATE = LocalDate.of(2027, 1, 18);

	final I_C_BPartner customer;
	final I_C_BPartner_Location shipTo;
	private final Map<String, I_M_Product> productsByNo = new HashMap<>();

	CTTourLabelTestData()
	{
		// the label ID comes from the document sequence DocumentNo_CT_TourLabel (prefix T); its database function is not available here
		final AtomicInteger nextLabelNo = new AtomicInteger(1000000);
		final IDocumentNoBuilderFactory documentNoBuilderFactory = Mockito.mock(IDocumentNoBuilderFactory.class, Mockito.RETURNS_DEEP_STUBS);
		Mockito.when(documentNoBuilderFactory.forTableName(Mockito.eq(I_CT_TourLabel.Table_Name), Mockito.anyInt(), Mockito.anyInt()).setFailOnError(true).build())
				.thenAnswer(invocation -> "T" + nextLabelNo.getAndIncrement());
		Services.registerService(IDocumentNoBuilderFactory.class, documentNoBuilderFactory);

		customer = newInstance(I_C_BPartner.class);
		customer.setValue("10045");
		customer.setName("Autohaus Muster GmbH");
		saveRecord(customer);

		shipTo = newInstance(I_C_BPartner_Location.class);
		shipTo.setC_BPartner_ID(customer.getC_BPartner_ID());
		shipTo.setBPartnerName("Autohaus Muster Filiale Nord");
		shipTo.setAddress("Hauptstr. 1\n79100 Freiburg");
		saveRecord(shipTo);
	}

	static I_CT_Tour tour(@NonNull final String tourRef)
	{
		final I_CT_Tour tour = newInstance(I_CT_Tour.class);
		tour.setTourRef(tourRef);
		saveRecord(tour);
		return tour;
	}

	/** a picking job of the given status with a line for the planning's schedule */
	static void pickingJob(@NonNull final String docStatus, @NonNull final I_M_Delivery_Planning planning)
	{
		final I_M_Picking_Job job = newInstance(I_M_Picking_Job.class);
		job.setDocStatus(docStatus);
		saveRecord(job);
		final I_M_Picking_Job_Line line = newInstance(I_M_Picking_Job_Line.class);
		line.setM_Picking_Job_ID(job.getM_Picking_Job_ID());
		line.setM_ShipmentSchedule_ID(planning.getM_ShipmentSchedule_ID());
		saveRecord(line);
	}

	/** the product with the given number; created at its first use */
	I_M_Product product(@NonNull final String productNo, @NonNull final String productName)
	{
		return productsByNo.computeIfAbsent(productNo, no -> {
			final I_M_Product product = newInstance(I_M_Product.class);
			product.setValue(no);
			product.setName(productName);
			saveRecord(product);
			return product;
		});
	}

	static I_M_ShipmentSchedule schedule(@NonNull final I_M_Delivery_Planning planning)
	{
		return InterfaceWrapperHelper.load(planning.getM_ShipmentSchedule_ID(), I_M_ShipmentSchedule.class);
	}

	I_C_Order order(@NonNull final String orderNo)
	{
		final I_C_Order order = newInstance(I_C_Order.class);
		order.setDocumentNo(orderNo);
		order.setC_BPartner_ID(customer.getC_BPartner_ID());
		saveRecord(order);
		return order;
	}

	/** A planning of the stop with one order line; {@code tour} {@code null} = no tour assignment yet. */
	I_M_Delivery_Planning planning(
			@NonNull final I_C_Order order,
			final int line,
			@NonNull final String stopKey,
			@Nullable final I_CT_Tour tour,
			final int stopSeqNo,
			@NonNull final String productNo,
			@NonNull final String productName,
			@NonNull final String qty,
			@Nullable final String commission)
	{
		final I_C_OrderLine orderLine = newInstance(I_C_OrderLine.class);
		orderLine.setC_Order_ID(order.getC_Order_ID());
		orderLine.setLine(line);
		// custom column without a generated getter: the POJO wrapper only accepts it set directly
		POJOWrapper.getWrapper(orderLine).setValue(CTStopJsonMapper.COLUMNNAME_C_OrderLine_EndCustomerReference, commission);
		saveRecord(orderLine);

		// what Connect-Transport is sent: the schedule's quantity to deliver, to its partner and location
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setC_Order_ID(order.getC_Order_ID());
		schedule.setC_OrderLine_ID(orderLine.getC_OrderLine_ID());
		schedule.setQtyToDeliver(new BigDecimal(qty));
		schedule.setC_BPartner_ID(customer.getC_BPartner_ID());
		schedule.setC_BPartner_Location_ID(shipTo.getC_BPartner_Location_ID());
		saveRecord(schedule);

		final I_M_Product product = product(productNo, productName);

		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		planning.setC_Order_ID(order.getC_Order_ID());
		planning.setC_OrderLine_ID(orderLine.getC_OrderLine_ID());
		planning.setM_Product_ID(product.getM_Product_ID());
		planning.setPlannedLoadedQuantity(new BigDecimal(qty));
		planning.setC_BPartner_ID(customer.getC_BPartner_ID());
		planning.setC_BPartner_Location_ID(shipTo.getC_BPartner_Location_ID());
		planning.setCT_RunDate(Timestamp.valueOf(RUN_DATE.atStartOfDay()));
		planning.setCT_StopKey(stopKey);
		planning.setCT_TourType("N");
		if (tour != null)
		{
			planning.setCT_Tour_ID(tour.getCT_Tour_ID());
			planning.setCT_StopSeqNo(stopSeqNo);
			planning.setCT_AssignedReceivedAt(Timestamp.valueOf(RUN_DATE.atStartOfDay()));
		}
		saveRecord(planning);
		sent(planning, qty);
		return planning;
	}

	/** a send carried the planning's stop with the given quantity (its snapshot line, as the send writes it); {@code null}: no quantity kept */
	static void sent(@NonNull final I_M_Delivery_Planning planning, @Nullable final String qty)
	{
		final I_CT_Send send = newInstance(I_CT_Send.class);
		saveRecord(send);
		final I_CT_Send_Planning snapshotLine = newInstance(I_CT_Send_Planning.class);
		snapshotLine.setCT_Send_ID(send.getCT_Send_ID());
		snapshotLine.setM_Delivery_Planning_ID(planning.getM_Delivery_Planning_ID());
		snapshotLine.setCT_StopKey(planning.getCT_StopKey());
		if (qty != null) // null: a snapshot line written before the quantity was kept
		{
			snapshotLine.setQty(new BigDecimal(qty));
		}
		saveRecord(snapshotLine);
	}

	/**
	 * the schedule's goods were picked, not shipped yet: as the shipment schedule updater has it then, the picked quantity moved from the quantity
	 * to deliver to the pick list quantity
	 */
	static void picked(@NonNull final I_M_Delivery_Planning planning, @NonNull final String qtyPicked)
	{
		final I_M_ShipmentSchedule schedule = schedule(planning);
		schedule.setQtyPickList(new BigDecimal(qtyPicked));
		schedule.setQtyToDeliver(schedule.getQtyToDeliver().subtract(new BigDecimal(qtyPicked)).max(BigDecimal.ZERO));
		saveRecord(schedule);
	}
}
