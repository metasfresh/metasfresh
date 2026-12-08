package de.metas.tourplanning.callout;

import de.metas.adempiere.model.I_C_Order;
import de.metas.organization.OrgId;
import de.metas.tourplanning.TourPlanningTestBase;
import de.metas.util.Services;
import org.adempiere.ad.callout.api.ICalloutField;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Callout {@link C_Order#setPreparationDate}: a hand-set tour of a (saved) purchase order is kept when the promised
 * date changes at a location without a to-be-fetched delivery plan; it is recomputed on a location change and in copy mode.
 */
class C_OrderTest extends TourPlanningTestBase
{
	private static final String SYSCONFIG_Fallback_PreparationDate = "de.metas.tourplanning.api.impl.OrderDeliveryDay.Fallback_PreparationDate";

	@Override
	protected void afterInit()
	{
		tour = createTour("tour01");
		tourVersion = createTourVersion(tour, LocalDate.of(2014, 1, 1));
		bpartner = createBPartner("bp1");
		bpLocation = createBPLocation(bpartner); // no delivery days at all => no to-be-fetched plan

		setSystemTime("07.09.2014 00:00:00.000");
		Services.get(ISysConfigBL.class).setValue(SYSCONFIG_Fallback_PreparationDate, false, ClientId.METASFRESH, OrgId.ANY);
	}

	@Test
	void datePromisedChanged_tourIsKept()
	{
		final I_C_Order order = createPurchaseOrderWithTour();

		new C_Order().setPreparationDate(order, field(I_C_Order.COLUMNNAME_DatePromised, false));

		assertThat(order.getM_Tour_ID()).isEqualTo(tour.getM_Tour_ID());
	}

	@Test
	void locationChanged_tourIsCleared()
	{
		final I_C_Order order = createPurchaseOrderWithTour();

		new C_Order().setPreparationDate(order, field(I_C_Order.COLUMNNAME_C_BPartner_Location_ID, false));

		assertThat(order.getM_Tour_ID()).isLessThanOrEqualTo(0);
	}

	@Test
	void recordCopyingMode_behavesAsToday_fallbackTrueAndKeepFalse_tourIsCleared()
	{
		final I_C_Order order = createPurchaseOrderWithTour();

		new C_Order().setPreparationDate(order, field(I_C_Order.COLUMNNAME_DatePromised, true));

		assertThat(order.getM_Tour_ID()).isLessThanOrEqualTo(0);
		// fallbackToDatePromised = true => the preparation date falls back to the promised date
		assertThat(order.getPreparationDate()).isNotNull();
	}

	/** Saved (so not new) purchase order; the tour is set only in memory so that no model interceptor touches it. */
	private I_C_Order createPurchaseOrderWithTour()
	{
		final I_C_Order order = newInstance(I_C_Order.class, contextProvider);
		order.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		order.setC_BPartner_Location_ID(bpLocation.getC_BPartner_Location_ID());
		order.setIsSOTrx(false);
		order.setDatePromised(toDateTimeTimestamp("08.09.2014 23:59:59.999"));
		saveRecord(order);

		order.setM_Tour_ID(tour.getM_Tour_ID());
		return order;
	}

	private static ICalloutField field(final String columnName, final boolean recordCopyingMode)
	{
		final ICalloutField field = mock(ICalloutField.class);
		when(field.getColumnName()).thenReturn(columnName);
		when(field.isRecordCopyingMode()).thenReturn(recordCopyingMode);
		return field;
	}
}
