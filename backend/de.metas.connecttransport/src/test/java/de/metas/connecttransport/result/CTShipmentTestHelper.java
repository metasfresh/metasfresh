package de.metas.connecttransport.result;

import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule_QtyPicked;
import de.metas.connecttransport.model.X_CT_Send;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_InOut;
import org.compiere.model.I_M_InOutLine;
import org.compiere.model.X_M_Delivery_Planning;
import org.compiere.model.X_M_InOut;
import org.compiere.util.TimeUtil;

import de.metas.bpartner.service.IBPartnerOrgBL;
import de.metas.organization.OrgId;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_OrgInfo;
import de.metas.i18n.IMsgBL;
import de.metas.i18n.impl.PlainMsgBL;
import de.metas.util.Services;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.ZoneId;
import java.time.LocalDate;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;

/** Plannings of a stop and the shipments that carry their goods, for the tests of the stop attachments */
public final class CTShipmentTestHelper
{
	private CTShipmentTestHelper()
	{
	}

	/** A planning of a finally sent stop, with its own shipment schedule */
	public static I_M_Delivery_Planning stopPlanning(final String stopKey, final LocalDate runDate, final LocalDate deliveryDate)
	{
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setC_BPartner_ID(1000001);
		schedule.setC_BPartner_Location_ID(Integer.parseInt(stopKey.split("-")[2]));
		schedule.setIsDeliveryDataLocked(true);
		saveRecord(schedule);

		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		planning.setIsCT_FinalSent(true);
		planning.setCT_StopKey(stopKey);
		planning.setCT_RunDate(TimeUtil.asTimestamp(runDate));
		planning.setCT_DeliveryDate(TimeUtil.asTimestamp(deliveryDate));
		planning.setCT_TourType(X_CT_Send.CT_TOURTYPE_Night);
		planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_P);
		saveRecord(planning);
		return planning;
	}

	public static I_M_InOut shipment(final String docStatus, final LocalDate movementDate)
	{
		final I_M_InOut shipment = newInstance(I_M_InOut.class);
		shipment.setIsSOTrx(true);
		shipment.setDocStatus(docStatus);
		shipment.setMovementDate(TimeUtil.asTimestamp(movementDate));
		saveRecord(shipment);
		return shipment;
	}

	public static I_M_InOut completedShipment(final LocalDate movementDate)
	{
		return shipment(X_M_InOut.DOCSTATUS_Completed, movementDate);
	}

	/** The shipment carries the goods of the planning's schedule: a line of it is allocated to the schedule ({@code M_ShipmentSchedule_QtyPicked}) */
	public static void carry(final I_M_InOut shipment, final I_M_Delivery_Planning planning)
	{
		final I_M_InOutLine line = newInstance(I_M_InOutLine.class);
		line.setM_InOut_ID(shipment.getM_InOut_ID());
		saveRecord(line);

		final I_M_ShipmentSchedule_QtyPicked qtyPicked = newInstance(I_M_ShipmentSchedule_QtyPicked.class);
		qtyPicked.setM_ShipmentSchedule_ID(planning.getM_ShipmentSchedule_ID());
		qtyPicked.setM_InOutLine_ID(line.getM_InOutLine_ID());
		qtyPicked.setQtyPicked(BigDecimal.ONE);
		saveRecord(qtyPicked);
	}

	public static Timestamp toTimestamp(final LocalDate date)
	{
		return TimeUtil.asTimestamp(date);
	}

	/** The services the labels of the delivery note come from: a message renders as {@code <language>_<key>}, the org's language is the given one. Call before the service is created. */
	public static void registerNoteLanguage(final String adLanguage)
	{
		Services.registerService(IMsgBL.class, new PlainMsgBL());
		final IBPartnerOrgBL partnerOrgBL = Mockito.mock(IBPartnerOrgBL.class);
		Mockito.when(partnerOrgBL.getOrgLanguageOrLoggedInUserLanguage(Mockito.any())).thenReturn(adLanguage);
		Services.registerService(IBPartnerOrgBL.class, partnerOrgBL);
	}

	/** An org with a business partner location: the language of the delivery note is that of the business partner */
	public static OrgId orgWithLocation(final ZoneId timeZone)
	{
		final OrgId orgId = AdempiereTestHelper.createOrgWithTimeZone(timeZone);
		final I_AD_OrgInfo orgInfo = Services.get(IQueryBL.class).createQueryBuilder(I_AD_OrgInfo.class)
				.addEqualsFilter(I_AD_OrgInfo.COLUMNNAME_AD_Org_ID, orgId)
				.create()
				.firstOnly(I_AD_OrgInfo.class);
		orgInfo.setOrg_BPartner_ID(1000001);
		orgInfo.setOrgBP_Location_ID(1000002);
		saveRecord(orgInfo);
		return orgId;
	}
}
