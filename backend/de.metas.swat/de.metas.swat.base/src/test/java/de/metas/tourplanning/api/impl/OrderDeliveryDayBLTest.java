/*
 * #%L
 * de.metas.swat.base
 * %%
 * Copyright (C) 2023 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

package de.metas.tourplanning.api.impl;

import de.metas.interfaces.I_C_OrderLine;
import de.metas.organization.OrgId;
import de.metas.tourplanning.TourPlanningTestBase;
import de.metas.tourplanning.api.IOrderDeliveryDayBL;
import de.metas.tourplanning.model.I_M_DeliveryDay;
import de.metas.util.Services;
import de.metas.util.calendar.ExcludeWeekendBusinessDayMatcher;
import de.metas.util.calendar.IBusinessDayMatcher;
import lombok.Builder;
import lombok.NonNull;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.assertj.core.api.Assertions;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Order;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.time.Month;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

class OrderDeliveryDayBLTest
{
	@Nested
	class computeLeadTimePreparationDate
	{
		private final IBusinessDayMatcher weekend = ExcludeWeekendBusinessDayMatcher.DEFAULT;

		// 2026-08-19 is a Wednesday; stepping back 6 working days (lead 7 -> step -6) skips the weekend to 2026-08-11.
		@Test
		void leadTime7_sixWorkingDaysBack_skipsWeekend()
		{
			assertThat(OrderDeliveryDayBL.computeLeadTimePreparationDate(LocalDate.of(2026, Month.AUGUST, 19), 7, weekend))
					.isEqualTo(LocalDate.of(2026, Month.AUGUST, 11));
		}

		@Test
		void leadTime0_and_1_yieldSameDay()
		{
			assertThat(OrderDeliveryDayBL.computeLeadTimePreparationDate(LocalDate.of(2026, Month.AUGUST, 19), 1, weekend))
					.isEqualTo(LocalDate.of(2026, Month.AUGUST, 19));
			assertThat(OrderDeliveryDayBL.computeLeadTimePreparationDate(LocalDate.of(2026, Month.AUGUST, 19), 0, weekend))
					.isEqualTo(LocalDate.of(2026, Month.AUGUST, 19));
		}

		@Test
		void negativeLeadTime_clampedToSameDay()
		{
			assertThat(OrderDeliveryDayBL.computeLeadTimePreparationDate(LocalDate.of(2026, Month.AUGUST, 19), -3, weekend))
					.isEqualTo(LocalDate.of(2026, Month.AUGUST, 19));
		}

		@Test
		void holidayOnTheBackwardPath_isSkipped()
		{
			// delivery Wed 2026-08-19, lead 7 -> step back 6 working days. Weekend-only lands 2026-08-11 (Tue).
			// Make Tue 2026-08-11 a holiday: the prep date is pushed one more business day back to Mon 2026-08-10.
			final LocalDate holiday = LocalDate.of(2026, Month.AUGUST, 11);
			final IBusinessDayMatcher weekendAndHoliday = date -> weekend.isBusinessDay(date) && !date.equals(holiday);

			assertThat(OrderDeliveryDayBL.computeLeadTimePreparationDate(LocalDate.of(2026, Month.AUGUST, 19), 7, weekendAndHoliday))
					.isEqualTo(LocalDate.of(2026, Month.AUGUST, 10));
		}
	}

	@Nested
	class computePreparationTime
	{
		@Test
		void daylightSaving_beginningOfSummerTime_minus_24h()
		{
			Assertions.assertThat(OrderDeliveryDayBL.computePreparationTime(ZonedDateTime.parse("2023-03-26T23:59:59+03:00[Europe/Bucharest]"), -24))
					.isEqualTo(ZonedDateTime.parse("2023-03-25T23:59:59+02:00[Europe/Bucharest]"));

			Assertions.assertThat(OrderDeliveryDayBL.computePreparationTime(ZonedDateTime.parse("2023-03-26T23:59:59+02:00[Europe/Berlin]"), -24))
					.isEqualTo(ZonedDateTime.parse("2023-03-25T23:59:59+01:00[Europe/Berlin]"));
		}
	}

	@Nested
	class computeDeliveryDateOrNull
	{
		private final ZoneId timeZone = ZoneId.systemDefault();

		@BeforeEach
		void init()
		{
			AdempiereTestHelper.get().init();
		}

		@Test
		void fallsBackToOrderDatePromised()
		{
			final I_C_Order order = createOrder(LocalDate.of(2019, Month.SEPTEMBER, 1));
			final I_C_OrderLine orderLine = prepareOrderLine().build();

			final ZonedDateTime deliveryDate = OrderDeliveryDayBL.computeDeliveryDateOrNull(order, orderLine, timeZone);
			assertThat(deliveryDate).isNotNull();
			assertThat(deliveryDate.toLocalDate()).isEqualTo(LocalDate.of(2019, Month.SEPTEMBER, 1));
		}

		@Test
		void prefersOrderLineDatePromisedOverHeader()
		{
			final I_C_Order order = createOrder(LocalDate.of(2019, Month.SEPTEMBER, 1));
			final I_C_OrderLine orderLine = prepareOrderLine()
					.datePromised(LocalDate.of(2019, Month.SEPTEMBER, 2))
					.build();

			final ZonedDateTime deliveryDate = OrderDeliveryDayBL.computeDeliveryDateOrNull(order, orderLine, timeZone);
			assertThat(deliveryDate).isNotNull();
			assertThat(deliveryDate.toLocalDate()).isEqualTo(LocalDate.of(2019, Month.SEPTEMBER, 2));
		}

		@Test
		void prefersPresetDateShippedOverDatePromised()
		{
			final I_C_Order order = createOrder(LocalDate.of(2019, Month.SEPTEMBER, 1));
			final I_C_OrderLine orderLine = prepareOrderLine()
					.datePromised(LocalDate.of(2019, Month.SEPTEMBER, 2))
					.presetDateShipped(LocalDate.of(2019, Month.SEPTEMBER, 3))
					.build();

			final ZonedDateTime deliveryDate = OrderDeliveryDayBL.computeDeliveryDateOrNull(order, orderLine, timeZone);
			assertThat(deliveryDate).isNotNull();
			assertThat(deliveryDate.toLocalDate()).isEqualTo(LocalDate.of(2019, Month.SEPTEMBER, 3));
		}

		@Test
		void returnsNullWhenNoDateAtAll()
		{
			final I_C_Order order = newInstance(I_C_Order.class);
			saveRecord(order);
			final I_C_OrderLine orderLine = prepareOrderLine().build();

			assertThat(OrderDeliveryDayBL.computeDeliveryDateOrNull(order, orderLine, timeZone)).isNull();
		}

		private I_C_Order createOrder(@NonNull final LocalDate datePromised)
		{
			final I_C_Order order = newInstance(I_C_Order.class);
			order.setDatePromised(TimeUtil.asTimestamp(datePromised));
			saveRecord(order);
			return order;
		}

		@Builder(builderMethodName = "prepareOrderLine", builderClassName = "_OrderLineBuilder")
		private I_C_OrderLine createOrderLine(final LocalDate datePromised, final LocalDate presetDateShipped)
		{
			final I_C_OrderLine orderLine = newInstance(I_C_OrderLine.class);
			orderLine.setDatePromised(TimeUtil.asTimestamp(datePromised));
			orderLine.setPresetDateShipped(TimeUtil.asTimestamp(presetDateShipped));
			saveRecord(orderLine);
			return orderLine;
		}
	}

	@Nested
	class keepExistingTourIfNoneFound extends TourPlanningTestBase
	{
		private static final String SYSCONFIG_Fallback_PreparationDate = "de.metas.tourplanning.api.impl.OrderDeliveryDay.Fallback_PreparationDate";

		private IOrderDeliveryDayBL orderDeliveryDayBL;

		@Override
		protected void afterInit()
		{
			tour = createTour("tour01");
			tourVersion = createTourVersion(tour, LocalDate.of(2014, 1, 1));
			bpartner = createBPartner("bp1");
			bpLocation = createBPLocation(bpartner);

			setSystemTime("07.09.2014 00:00:00.000");
			Services.get(ISysConfigBL.class).setValue(SYSCONFIG_Fallback_PreparationDate, false, ClientId.METASFRESH, OrgId.ANY);
			orderDeliveryDayBL = Services.get(IOrderDeliveryDayBL.class);
		}

		/** Saved (so not new) order with the tour set only in memory, so that no model interceptor touches it. */
		private I_C_Order createOrderWithTour(final boolean isSOTrx)
		{
			final I_C_Order order = newInstance(I_C_Order.class, contextProvider);
			order.setC_BPartner_ID(bpartner.getC_BPartner_ID());
			order.setC_BPartner_Location_ID(bpLocation.getC_BPartner_Location_ID());
			order.setIsSOTrx(isSOTrx);
			order.setDatePromised(toDateTimeTimestamp("08.09.2014 23:59:59.999"));
			saveRecord(order);

			order.setM_Tour_ID(tour.getM_Tour_ID());
			return order;
		}

		private void createToBeFetchedDeliveryDay(final String deliveryDateTime)
		{
			// a to-be-fetched (pickup) delivery day requires a vendor partner (M_DeliveryDay interceptor)
			bpartner.setIsVendor(true);
			saveRecord(bpartner);
			final I_M_DeliveryDay dd = createDeliveryDay(deliveryDateTime, 5, bpartner.getC_BPartner_ID(), bpLocation.getC_BPartner_Location_ID());
			dd.setIsToBeFetched(true);
			saveRecord(dd);
		}

		@Test
		void purchase_keep_noToBeFetchedPlan_tourIsKept()
		{
			// only a not-to-be-fetched day exists for the location
			createDeliveryDay("08.09.2014 15:00:00.000", 5, bpartner.getC_BPartner_ID(), bpLocation.getC_BPartner_Location_ID());
			final I_C_Order order = createOrderWithTour(false);

			orderDeliveryDayBL.setPreparationDateAndTour(order, false, true);

			assertThat(order.getM_Tour_ID()).isEqualTo(tour.getM_Tour_ID());
		}

		@Test
		void purchase_keep_toBeFetchedPlanExistsButNotMatching_tourIsCleared()
		{
			// to-be-fetched day exists but is after the promised date => no match
			createToBeFetchedDeliveryDay("15.09.2014 15:00:00.000");
			final I_C_Order order = createOrderWithTour(false);

			orderDeliveryDayBL.setPreparationDateAndTour(order, false, true);

			assertThat(order.getM_Tour_ID()).isLessThanOrEqualTo(0);
		}

		@Test
		void purchase_noKeep_noToBeFetchedPlan_tourIsCleared()
		{
			createDeliveryDay("08.09.2014 15:00:00.000", 5, bpartner.getC_BPartner_ID(), bpLocation.getC_BPartner_Location_ID());
			final I_C_Order order = createOrderWithTour(false);

			orderDeliveryDayBL.setPreparationDateAndTour(order, false, false);

			assertThat(order.getM_Tour_ID()).isLessThanOrEqualTo(0);
		}

		@Test
		void purchase_twoArgOverload_meansNoKeep_tourIsCleared()
		{
			createDeliveryDay("08.09.2014 15:00:00.000", 5, bpartner.getC_BPartner_ID(), bpLocation.getC_BPartner_Location_ID());
			final I_C_Order order = createOrderWithTour(false);

			orderDeliveryDayBL.setPreparationDateAndTour(order, false);

			assertThat(order.getM_Tour_ID()).isLessThanOrEqualTo(0);
		}

		@Test
		void sales_keep_tourIsCleared()
		{
			// delivery day of another partner location (a day without partner/location would match every order)
			final I_C_BPartner otherBpartner = createBPartner("bp2");
			final I_C_BPartner_Location otherLocation = createBPLocation(otherBpartner);
			createDeliveryDay("07.09.2014 15:00:00.000", 5, otherBpartner.getC_BPartner_ID(), otherLocation.getC_BPartner_Location_ID());
			final I_C_Order order = createOrderWithTour(true);

			orderDeliveryDayBL.setPreparationDateAndTour(order, false, true);

			assertThat(order.getM_Tour_ID()).isLessThanOrEqualTo(0);
		}

		@ParameterizedTest
		@CsvSource({
				// isSOTrx, isNew, datePromisedChanged, locationChanged, expected
				"false, false, true,  false, true",
				"true,  false, true,  false, false",
				"false, true,  true,  false, false",
				"false, false, false, false, false",
				"false, false, true,  true,  false",
		})
		void isKeepExistingTourIfNoneFound(final boolean isSOTrx, final boolean isNew, final boolean datePromisedChanged, final boolean locationChanged, final boolean expected)
		{
			final I_C_Order order = newInstance(I_C_Order.class, contextProvider);
			order.setIsSOTrx(isSOTrx);
			if (!isNew)
			{
				saveRecord(order);
			}
			assertThat(InterfaceWrapperHelper.isNew(order)).isEqualTo(isNew);

			assertThat(orderDeliveryDayBL.isKeepExistingTourIfNoneFound(order, datePromisedChanged, locationChanged)).isEqualTo(expected);
		}
	}
}
