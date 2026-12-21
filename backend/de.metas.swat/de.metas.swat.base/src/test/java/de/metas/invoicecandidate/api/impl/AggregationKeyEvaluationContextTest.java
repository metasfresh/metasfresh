/*
 * #%L
 * de.metas.swat.base
 * %%
 * Copyright (C) 2026 metas GmbH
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

package de.metas.invoicecandidate.api.impl;

import de.metas.aggregation.api.AggregationKey;
import de.metas.invoicecandidate.model.I_C_Invoice_Candidate;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_InOut;
import org.compiere.model.I_M_InOutLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;

import static de.metas.invoicecandidate.api.impl.AggregationKeyEvaluationContext.ATTRIBUTE_CODE_AggregatePer_InOut_BPLocation_ID;
import static de.metas.invoicecandidate.api.impl.AggregationKeyEvaluationContext.ATTRIBUTE_CODE_AggregatePer_ShipTo_BuyerVATaxID;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AggregationKeyEvaluationContextTest
{
	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();
	}

	@Nested
	class ShipTo_BuyerVATaxID
	{
		@Test
		void isSupportedVariable()
		{
			final AggregationKeyEvaluationContext ctx = AggregationKeyEvaluationContext.builder()
					.invoiceCandidate(salesInvoiceCandidate(null))
					.build();

			assertThat(ctx.has_Variable(ATTRIBUTE_CODE_AggregatePer_ShipTo_BuyerVATaxID)).isTrue();
		}

		@Test
		void shipmentLine_shipToWithOwnVATaxID()
		{
			final I_C_BPartner_Location shipTo = location(" NL100000010B01 ");

			final AggregationKeyEvaluationContext ctx = AggregationKeyEvaluationContext.builder()
					.invoiceCandidate(salesInvoiceCandidate(null))
					.inoutLine(shipmentLine(shipTo))
					.build();

			assertThat(ctx.get_ValueAsString(ATTRIBUTE_CODE_AggregatePer_ShipTo_BuyerVATaxID)).isEqualTo("NL100000010B01");
		}

		@Test
		void shipmentLines_toDifferentShipTos_withSameVATaxID_giveSameValue()
		{
			final String vatOfFirstShipTo = AggregationKeyEvaluationContext.builder()
					.invoiceCandidate(salesInvoiceCandidate(null))
					.inoutLine(shipmentLine(location("NL100000010B01")))
					.build()
					.get_ValueAsString(ATTRIBUTE_CODE_AggregatePer_ShipTo_BuyerVATaxID);
			final String vatOfSecondShipTo = AggregationKeyEvaluationContext.builder()
					.invoiceCandidate(salesInvoiceCandidate(null))
					.inoutLine(shipmentLine(location("NL100000010B01")))
					.build()
					.get_ValueAsString(ATTRIBUTE_CODE_AggregatePer_ShipTo_BuyerVATaxID);

			assertThat(vatOfFirstShipTo).isEqualTo("NL100000010B01");
			assertThat(vatOfFirstShipTo).isEqualTo(vatOfSecondShipTo);
		}

		@Test
		void shipmentLines_toDifferentShipTos_withDifferentVATaxIDs_giveDifferentValues()
		{
			final String vatOfFirstShipTo = AggregationKeyEvaluationContext.builder()
					.invoiceCandidate(salesInvoiceCandidate(null))
					.inoutLine(shipmentLine(location("NL100000010B01")))
					.build()
					.get_ValueAsString(ATTRIBUTE_CODE_AggregatePer_ShipTo_BuyerVATaxID);
			final String vatOfSecondShipTo = AggregationKeyEvaluationContext.builder()
					.invoiceCandidate(salesInvoiceCandidate(null))
					.inoutLine(shipmentLine(location("NL100000058B01")))
					.build()
					.get_ValueAsString(ATTRIBUTE_CODE_AggregatePer_ShipTo_BuyerVATaxID);

			assertThat(vatOfFirstShipTo).isEqualTo("NL100000010B01");
			assertThat(vatOfSecondShipTo).isEqualTo("NL100000058B01");
			assertThat(vatOfFirstShipTo).isNotEqualTo(vatOfSecondShipTo);
		}

		@Test
		void shipmentLine_shipToWithoutOwnVATaxID_ignoresThePartnersHeaderVATaxID()
		{
			final I_C_BPartner_Location shipTo = location(null);

			final AggregationKeyEvaluationContext ctx = AggregationKeyEvaluationContext.builder()
					.invoiceCandidate(salesInvoiceCandidate(null))
					.inoutLine(shipmentLine(shipTo))
					.build();

			assertThat(ctx.get_ValueAsString(ATTRIBUTE_CODE_AggregatePer_ShipTo_BuyerVATaxID)).isEqualTo("-");
		}

		@Test
		void noShipmentLine_dropShipOrder_takesTheDropShipLocation()
		{
			final I_C_BPartner_Location billLocation = location("DE100000016");
			final I_C_BPartner_Location dropShipLocation = location("NL100000058B01");
			final I_C_Order order = newInstance(I_C_Order.class);
			order.setIsSOTrx(true);
			order.setC_BPartner_ID(billLocation.getC_BPartner_ID());
			order.setC_BPartner_Location_ID(billLocation.getC_BPartner_Location_ID());
			order.setIsDropShip(true);
			order.setDropShip_BPartner_ID(dropShipLocation.getC_BPartner_ID());
			order.setDropShip_Location_ID(dropShipLocation.getC_BPartner_Location_ID());
			saveRecord(order);

			final AggregationKeyEvaluationContext ctx = AggregationKeyEvaluationContext.builder()
					.invoiceCandidate(salesInvoiceCandidate(order))
					.build();

			assertThat(ctx.get_ValueAsString(ATTRIBUTE_CODE_AggregatePer_ShipTo_BuyerVATaxID)).isEqualTo("NL100000058B01");
		}

		@Test
		void shipmentLine_winsOverTheOrdersShipTo()
		{
			final I_C_BPartner_Location orderShipTo = location("NL100000058B01");
			final I_C_Order order = newInstance(I_C_Order.class);
			order.setIsSOTrx(true);
			order.setC_BPartner_ID(orderShipTo.getC_BPartner_ID());
			order.setC_BPartner_Location_ID(orderShipTo.getC_BPartner_Location_ID());
			saveRecord(order);

			final AggregationKeyEvaluationContext ctx = AggregationKeyEvaluationContext.builder()
					.invoiceCandidate(salesInvoiceCandidate(order))
					.inoutLine(shipmentLine(location("NL100000010B01")))
					.build();

			assertThat(ctx.get_ValueAsString(ATTRIBUTE_CODE_AggregatePer_ShipTo_BuyerVATaxID)).isEqualTo("NL100000010B01");
		}

		@Test
		void headerAggregationKey_placeholderIsResolved()
		{
			final AggregationKeyEvaluationContext ctx = AggregationKeyEvaluationContext.builder()
					.invoiceCandidate(salesInvoiceCandidate(null))
					.inoutLine(shipmentLine(location("NL100000010B01")))
					.build();

			final AggregationKey unparsed = new AggregationKey("1000000#123#@" + ATTRIBUTE_CODE_AggregatePer_ShipTo_BuyerVATaxID + "@#456");

			assertThat(unparsed.parse(ctx).getAggregationKeyString()).isEqualTo("1000000#123#NL100000010B01#456");
		}

		@Test
		void shipmentLocationOfAnotherPartner_failsWithAClearMessage()
		{
			final I_C_BPartner_Location shipTo = location("NL100000010B01");
			final I_M_InOutLine shipmentLine = shipmentLine(shipTo);
			final I_C_BPartner otherPartner = newInstance(I_C_BPartner.class);
			saveRecord(otherPartner);
			final I_M_InOut shipment = shipmentLine.getM_InOut();
			shipment.setC_BPartner_ID(otherPartner.getC_BPartner_ID());
			saveRecord(shipment);

			final AggregationKeyEvaluationContext ctx = AggregationKeyEvaluationContext.builder()
					.invoiceCandidate(salesInvoiceCandidate(null))
					.inoutLine(shipmentLine)
					.build();

			assertThatThrownBy(() -> ctx.get_ValueAsString(ATTRIBUTE_CODE_AggregatePer_ShipTo_BuyerVATaxID))
					.isNotInstanceOf(NullPointerException.class)
					.hasMessageContaining("BPartner location not found");
		}

		@Test
		void noShipmentLineAndNoOrder()
		{
			final AggregationKeyEvaluationContext ctx = AggregationKeyEvaluationContext.builder()
					.invoiceCandidate(salesInvoiceCandidate(null))
					.build();

			assertThat(ctx.get_ValueAsString(ATTRIBUTE_CODE_AggregatePer_ShipTo_BuyerVATaxID)).isEqualTo("-");
		}

		@Test
		void purchaseInvoiceCandidate_isNotSplitByVATaxID()
		{
			final I_C_Invoice_Candidate purchaseCandidate = newInstance(I_C_Invoice_Candidate.class);
			purchaseCandidate.setIsSOTrx(false);
			saveRecord(purchaseCandidate);

			final AggregationKeyEvaluationContext ctx = AggregationKeyEvaluationContext.builder()
					.invoiceCandidate(purchaseCandidate)
					.inoutLine(shipmentLine(location("NL100000010B01")))
					.build();

			assertThat(ctx.get_ValueAsString(ATTRIBUTE_CODE_AggregatePer_ShipTo_BuyerVATaxID)).isEqualTo("-");
		}
	}

	@Nested
	class InOut_BPLocation_ID
	{
		@Test
		void shipmentLine_takesTheShipmentsLocation()
		{
			final I_C_BPartner_Location shipTo = location(null);

			final AggregationKeyEvaluationContext ctx = AggregationKeyEvaluationContext.builder()
					.invoiceCandidate(salesInvoiceCandidate(null))
					.inoutLine(shipmentLine(shipTo))
					.build();

			assertThat(ctx.get_ValueAsString(ATTRIBUTE_CODE_AggregatePer_InOut_BPLocation_ID)).isEqualTo(String.valueOf(shipTo.getC_BPartner_Location_ID()));
		}

		@Test
		void noShipmentLine_takesTheOrdersLocation()
		{
			final I_C_BPartner_Location orderLocation = location(null);
			final I_C_Order order = newInstance(I_C_Order.class);
			order.setIsSOTrx(true);
			order.setC_BPartner_ID(orderLocation.getC_BPartner_ID());
			order.setC_BPartner_Location_ID(orderLocation.getC_BPartner_Location_ID());
			saveRecord(order);

			final AggregationKeyEvaluationContext ctx = AggregationKeyEvaluationContext.builder()
					.invoiceCandidate(salesInvoiceCandidate(order))
					.build();

			assertThat(ctx.get_ValueAsString(ATTRIBUTE_CODE_AggregatePer_InOut_BPLocation_ID)).isEqualTo(String.valueOf(orderLocation.getC_BPartner_Location_ID()));
		}

		@Test
		void noShipmentLineAndNoOrder()
		{
			final AggregationKeyEvaluationContext ctx = AggregationKeyEvaluationContext.builder()
					.invoiceCandidate(salesInvoiceCandidate(null))
					.build();

			assertThat(ctx.get_ValueAsString(ATTRIBUTE_CODE_AggregatePer_InOut_BPLocation_ID)).isEqualTo("-1");
		}
	}

	private static I_C_Invoice_Candidate salesInvoiceCandidate(@Nullable final I_C_Order order)
	{
		final I_C_Invoice_Candidate ic = newInstance(I_C_Invoice_Candidate.class);
		ic.setIsSOTrx(true);
		if (order != null)
		{
			ic.setC_Order_ID(order.getC_Order_ID());
		}
		saveRecord(ic);
		return ic;
	}

	private static I_C_BPartner_Location location(@Nullable final String vatTaxId)
	{
		final I_C_BPartner partner = newInstance(I_C_BPartner.class);
		partner.setVATaxID("NL100000034B01"); // the partner's own header VAT ID, never the buyer's
		saveRecord(partner);

		final I_C_BPartner_Location location = newInstance(I_C_BPartner_Location.class);
		location.setC_BPartner_ID(partner.getC_BPartner_ID());
		location.setVATaxID(vatTaxId);
		saveRecord(location);
		return location;
	}

	private static I_M_InOutLine shipmentLine(final I_C_BPartner_Location shipTo)
	{
		final I_M_InOut shipment = newInstance(I_M_InOut.class);
		shipment.setIsSOTrx(true);
		shipment.setC_BPartner_ID(shipTo.getC_BPartner_ID());
		shipment.setC_BPartner_Location_ID(shipTo.getC_BPartner_Location_ID());
		saveRecord(shipment);

		final I_M_InOutLine shipmentLine = newInstance(I_M_InOutLine.class);
		shipmentLine.setM_InOut_ID(shipment.getM_InOut_ID());
		saveRecord(shipmentLine);
		return shipmentLine;
	}
}
