package de.metas.connecttransport.picking;

import de.metas.comments.CommentsRepository;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.lock.CTLockService;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTPlanningEnsurer;
import de.metas.connecttransport.send.CTShippingTypeFilter;
import de.metas.connecttransport.send.CTSqlCondition;
import de.metas.deliveryplanning.DeliveryPlanningService;
import de.metas.i18n.IMsgBL;
import de.metas.i18n.TranslatableStrings;
import de.metas.i18n.impl.PlainMsgBL;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.OrderId;
import de.metas.shipping.TransportDirection;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.X_M_Delivery_Planning;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.sql.Timestamp;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.Set;
import java.util.TimeZone;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;

/**
 * "Release for picking without Connect-Transport": the back office releases a sales order for picking by hand; the current planning of every open
 * Connect-Transport schedule of the order gets {@code CT_PickingReleasedAt}, and the note goes into one comment on the order.
 */
public class CTPickingReleaseServiceTest
{
	private static final ZonedDateTime NOW = ZonedDateTime.of(2026, 11, 23, 15, 0, 0, 0, ZoneId.of("Europe/Berlin"));

	private TimeZone jvmTimeZoneBackup;
	private CommentsRepository commentsRepository;
	private CTPickingReleaseService service;
	private I_C_Order order;
	private final Set<ShipmentScheduleId> ctScheduleIds = new HashSet<>();

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		jvmTimeZoneBackup = TimeZone.getDefault();
		TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"));
		SystemTime.setFixedTimeSource(NOW);
		Services.registerService(IMsgBL.class, new PlainMsgBL()); // renders an AD_Message as "key - param, param, ..."

		commentsRepository = Mockito.mock(CommentsRepository.class);
		final DeliveryPlanningService deliveryPlanningService = Mockito.mock(DeliveryPlanningService.class);
		Mockito.doAnswer(invocation -> {
			final I_M_ShipmentSchedule schedule = invocation.getArgument(0);
			final I_M_Delivery_Planning generated = newInstance(I_M_Delivery_Planning.class);
			generated.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
			generated.setTransportDirection(TransportDirection.Outgoing.getCode());
			saveRecord(generated);
			return null;
		}).when(deliveryPlanningService).generateOutgoingDeliveryPlanning(any());

		final CTDeliveryPlanningRepository planningRepository = new CTDeliveryPlanningRepository();
		service = new CTPickingReleaseService(
				new CTPlanningEnsurer(deliveryPlanningService, planningRepository),
				planningRepository,
				new CTShippingTypeFilter()
				{
					@Override
					public boolean isCTShippingType(@NonNull final ShipmentScheduleId shipmentScheduleId)
					{
						return ctScheduleIds.contains(shipmentScheduleId);
					}

					@Override
					public CTSqlCondition toSqlCondition(@NonNull final String shipmentScheduleAlias)
					{
						throw new AssertionError("the release decides in Java");
					}
				},
				commentsRepository);

		order = newInstance(I_C_Order.class);
		order.setDocumentNo("SO-1");
		order.setIsSOTrx(true);
		saveRecord(order);
	}

	@AfterEach
	public void afterEach()
	{
		SystemTime.resetTimeSource();
		TimeZone.setDefault(jvmTimeZoneBackup);
	}

	@Test
	public void releasesTheCurrentPlanningOfEachOpenCTSchedule_andWritesOneCommentWithTheNote()
	{
		final I_M_ShipmentSchedule ctSchedule = newSchedule(true, false);
		final I_M_Delivery_Planning olderPlanning = newPlanning(ctSchedule);
		final I_M_Delivery_Planning currentPlanning = newPlanning(ctSchedule);
		final I_M_ShipmentSchedule ctScheduleWithoutPlanning = newSchedule(true, false);
		final I_M_ShipmentSchedule otherShipperSchedule = newSchedule(false, false);
		final I_M_Delivery_Planning otherShipperPlanning = newPlanning(otherShipperSchedule);
		final I_M_ShipmentSchedule processedCTSchedule = newSchedule(true, true);
		final I_M_Delivery_Planning processedPlanning = newPlanning(processedCTSchedule);

		service.releaseForPicking(OrderId.ofRepoId(order.getC_Order_ID()), "Connect-Transport is down");

		refresh(currentPlanning);
		refresh(olderPlanning);
		refresh(otherShipperPlanning);
		refresh(processedPlanning);
		assertThat(currentPlanning.getCT_PickingReleasedAt()).isEqualTo(Timestamp.from(NOW.toInstant()));
		assertThat(olderPlanning.getCT_PickingReleasedAt()).as("not the current planning").isNull();
		assertThat(otherShipperPlanning.getCT_PickingReleasedAt()).as("not a Connect-Transport schedule").isNull();
		assertThat(processedPlanning.getCT_PickingReleasedAt()).as("schedule processed").isNull();

		final I_M_Delivery_Planning created = new CTDeliveryPlanningRepository()
				.getCurrentPlanning(ShipmentScheduleId.ofRepoId(ctScheduleWithoutPlanning.getM_ShipmentSchedule_ID()))
				.orElseThrow(() -> new AssertionError("a planning is created for the schedule without one"));
		assertThat(created.getCT_PickingReleasedAt()).isEqualTo(Timestamp.from(NOW.toInstant()));

		final ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
		Mockito.verify(commentsRepository, Mockito.times(1)).createCommentEntry(text.capture(), any());
		// no logged-in user here: the comment names Connect-Transport; the date and time is translated per language
		assertThat(text.getValue()).isEqualTo(CTPickingReleaseService.MSG_PickingReleasedComment.toAD_Message()
				+ " - Connect-Transport, "
				+ TranslatableStrings.dateAndTime(NOW).getDefaultValue()
				+ ", Connect-Transport is down");
	}

	@Test
	public void orderWithoutOpenCTSchedule_isRefused_nothingChanged()
	{
		final I_M_ShipmentSchedule otherShipperSchedule = newSchedule(false, false);
		final I_M_Delivery_Planning otherShipperPlanning = newPlanning(otherShipperSchedule);

		assertThatThrownBy(() -> service.releaseForPicking(OrderId.ofRepoId(order.getC_Order_ID()), "note"))
				.hasMessageContaining(CTLockService.MSG_OrderNotCTRelevant.toAD_Message());

		refresh(otherShipperPlanning);
		assertThat(otherShipperPlanning.getCT_PickingReleasedAt()).isNull();
		Mockito.verify(commentsRepository, Mockito.never()).createCommentEntry(any(), any());
		assertThat(service.hasOpenCTSchedule(OrderId.ofRepoId(order.getC_Order_ID()))).isFalse();
	}

	/** Connect-Transport reported the stop delivered: the gate never opens for it, so the release leaves it out and refuses if nothing else is left. */
	@Test
	public void deliveredStop_isNotReleased_orderWithOnlyDeliveredStops_isRefused_nothingChanged()
	{
		final I_M_Delivery_Planning delivered = newPlanning(newSchedule(true, false));
		delivered.setCT_Status(X_M_Delivery_Planning.CT_STATUS_D);
		saveRecord(delivered);

		assertThatThrownBy(() -> service.releaseForPicking(OrderId.ofRepoId(order.getC_Order_ID()), "note"))
				.hasMessageContaining(CTPickingReleaseService.MSG_DeliveredNotReleasable.toAD_Message());

		refresh(delivered);
		assertThat(delivered.getCT_PickingReleasedAt()).isNull();
		Mockito.verify(commentsRepository, Mockito.never()).createCommentEntry(any(), any());
	}

	@Test
	public void deliveredStop_isLeftOut_theOtherStopsOfTheOrderAreReleased()
	{
		final I_M_Delivery_Planning delivered = newPlanning(newSchedule(true, false));
		delivered.setCT_Status(X_M_Delivery_Planning.CT_STATUS_D);
		saveRecord(delivered);
		final I_M_Delivery_Planning open = newPlanning(newSchedule(true, false));

		service.releaseForPicking(OrderId.ofRepoId(order.getC_Order_ID()), "note");

		refresh(delivered);
		refresh(open);
		assertThat(delivered.getCT_PickingReleasedAt()).isNull();
		assertThat(open.getCT_PickingReleasedAt()).isEqualTo(Timestamp.from(NOW.toInstant()));
		Mockito.verify(commentsRepository, Mockito.times(1)).createCommentEntry(any(), any());
	}

	private I_M_ShipmentSchedule newSchedule(final boolean isCT, final boolean isProcessed)
	{
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setC_Order_ID(order.getC_Order_ID());
		schedule.setProcessed(isProcessed);
		saveRecord(schedule);
		if (isCT)
		{
			ctScheduleIds.add(ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID()));
		}
		return schedule;
	}

	private static I_M_Delivery_Planning newPlanning(final I_M_ShipmentSchedule schedule)
	{
		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		planning.setTransportDirection(TransportDirection.Outgoing.getCode());
		saveRecord(planning);
		return planning;
	}
}
