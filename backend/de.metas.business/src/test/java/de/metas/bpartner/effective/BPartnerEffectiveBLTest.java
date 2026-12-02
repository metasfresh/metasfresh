/*
 * #%L
 * de.metas.business
 * %%
 * Copyright (C) 2025 metas GmbH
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

package de.metas.bpartner.effective;

import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.incoterms.Incoterms;
import de.metas.incoterms.IncotermsId;
import de.metas.freighcost.FreightCostRule;
import de.metas.lang.SOTrx;
import de.metas.order.DeliveryRule;
import de.metas.order.DeliveryViaRule;
import de.metas.order.InvoiceRule;
import de.metas.organization.OrgId;
import de.metas.payment.PaymentRule;
import de.metas.payment.paymentterm.PaymentTermId;
import de.metas.pricing.PricingSystemId;
import de.metas.user.UserId;
import de.metas.util.StringUtils;
import lombok.Builder;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_C_BP_Group;
import org.compiere.model.I_C_BP_Relation;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Incoterms;
import org.compiere.model.I_C_PaymentTerm;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;

import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

public class BPartnerEffectiveBLTest
{
	private BPartnerEffectiveBL bpartnerEffectiveBL;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		bpartnerEffectiveBL = BPartnerEffectiveBL.newInstanceForUnitTesting();
	}

	@Test
	public void getEffectiveValue_defaultIsUsedTest()
	{
		final BPartnerId bPartnerId = setup().build();
		final BPartnerEffective bPartnerEffective = bpartnerEffectiveBL.getById(bPartnerId);
		assertThat(bPartnerEffective.getPricingSystemId(SOTrx.SALES)).isNull();
		assertThat(bPartnerEffective.getPricingSystemId(SOTrx.PURCHASE)).isNull();
		assertThat(bPartnerEffective.getPaymentTermId(SOTrx.SALES)).isNull();
		assertThat(bPartnerEffective.getPaymentTermId(SOTrx.PURCHASE)).isNull();
		assertThat(bPartnerEffective.getPaymentRule(SOTrx.SALES).isOnCredit()).isTrue();
		assertThat(bPartnerEffective.getPaymentRule(SOTrx.PURCHASE).isOnCredit()).isTrue();
		assertThat(bPartnerEffective.getInvoiceRule(SOTrx.SALES).isAfterDelivery()).isTrue();
		assertThat(bPartnerEffective.getInvoiceRule(SOTrx.PURCHASE).isAfterDelivery()).isTrue();
		assertThat(bPartnerEffective.isAutoInvoice(SOTrx.SALES)).isFalse();
		assertThat(bPartnerEffective.isAutoInvoice(SOTrx.PURCHASE)).isFalse();
		assertThat(bPartnerEffective.getIncoterms(SOTrx.SALES)).isNull();
		assertThat(bPartnerEffective.getIncoterms(SOTrx.PURCHASE)).isNull();

		final I_C_PaymentTerm paymentTerm = InterfaceWrapperHelper.newInstance(I_C_PaymentTerm.class);
		paymentTerm.setName("TestPaymentTerm");
		paymentTerm.setValue("TestPaymentTermValue");
		paymentTerm.setIsDefault(true);
		saveRecord(paymentTerm);
		final PaymentTermId paymentTermId = PaymentTermId.ofRepoId(paymentTerm.getC_PaymentTerm_ID());

		final I_C_Incoterms incotermsRecord = InterfaceWrapperHelper.newInstance(I_C_Incoterms.class);
		incotermsRecord.setName("TestIncoterms");
		incotermsRecord.setValue("TestIncotermsValue");
		incotermsRecord.setDefaultLocation("TestIncotermsDefaultLocation");
		incotermsRecord.setIsDefault(true);
		saveRecord(incotermsRecord);
		final IncotermsId incotermsId = IncotermsId.ofRepoId(incotermsRecord.getC_Incoterms_ID());

		final BPartnerEffective bPartnerEffectiveAfterDefaultSetup = bpartnerEffectiveBL.getById(bPartnerId);
		assertThat(PaymentTermId.equals(bPartnerEffectiveAfterDefaultSetup.getPaymentTermId(SOTrx.SALES), paymentTermId)).isTrue();
		assertThat(PaymentTermId.equals(bPartnerEffectiveAfterDefaultSetup.getPaymentTermId(SOTrx.PURCHASE), paymentTermId)).isTrue();

		final Incoterms incoterms = bPartnerEffectiveAfterDefaultSetup.getIncoterms(SOTrx.SALES);
		assertThat(incoterms).isNotNull();
		assertThat(IncotermsId.equals(incoterms.getId(), incotermsId)).isTrue();
		assertThat(incoterms.getName()).isEqualTo("TestIncoterms");
		assertThat(incoterms.getValue()).isEqualTo("TestIncotermsValue");
		assertThat(incoterms.getLocationEffective()).isEqualTo("TestIncotermsDefaultLocation");

		final Incoterms poIncoterms = bPartnerEffectiveAfterDefaultSetup.getIncoterms(SOTrx.PURCHASE);
		assertThat(poIncoterms).isNotNull();
		assertThat(IncotermsId.equals(poIncoterms.getId(), incotermsId)).isTrue();
		assertThat(poIncoterms.getName()).isEqualTo("TestIncoterms");
		assertThat(poIncoterms.getValue()).isEqualTo("TestIncotermsValue");
		assertThat(poIncoterms.getLocationEffective()).isEqualTo("TestIncotermsDefaultLocation");
	}

	@Test
	public void getEffectiveValue_parentGroupIsUsedTest()
	{
		final BPartnerId bPartnerId = setup()
				.parentBPGroup_PricingSystemId(PricingSystemId.ofRepoId(1))
				.parentBPGroup_poPricingSystemId(PricingSystemId.ofRepoId(2))
				.parentBPGroup_PaymentTermId(PaymentTermId.ofRepoId(3))
				.parentBPGroup_poPaymentTermId(PaymentTermId.ofRepoId(4))
				.parentBPGroup_PaymentRule(PaymentRule.PayPal)
				.parentBPGroup_poPaymentRule(PaymentRule.PayPal)
				.parentBPGroup_InvoiceRule(InvoiceRule.OrderCompletelyDelivered)
				.parentBPGroup_isAutoInvoice(true)
				.parentBPGroup_incoterms(Incoterms.builder()
						.id(IncotermsId.ofRepoId(5))
						.name("TestIncoterms")
						.value("TestIncotermsValue")
						.locationEffective("TestIncotermsLocation")
						.orgId(OrgId.ANY)
						.build())
				.parentBPGroup_poIncoterms(Incoterms.builder()
						.id(IncotermsId.ofRepoId(6))
						.name("TestPoIncoterms")
						.value("TestPoIncotermsValue")
						.locationEffective("TestPoIncotermsLocation")
						.orgId(OrgId.ANY)
						.build())
				.build();

		final BPartnerEffective bPartnerEffective = bpartnerEffectiveBL.getById(bPartnerId);
		assertThat(PricingSystemId.equals(bPartnerEffective.getPricingSystemId(SOTrx.SALES), PricingSystemId.ofRepoId(1))).isTrue();
		assertThat(PricingSystemId.equals(bPartnerEffective.getPricingSystemId(SOTrx.PURCHASE), PricingSystemId.ofRepoId(2))).isTrue();
		assertThat(PaymentTermId.equals(bPartnerEffective.getPaymentTermId(SOTrx.SALES), PaymentTermId.ofRepoId(3))).isTrue();
		assertThat(PaymentTermId.equals(bPartnerEffective.getPaymentTermId(SOTrx.PURCHASE), PaymentTermId.ofRepoId(4))).isTrue();
		assertThat(bPartnerEffective.getPaymentRule(SOTrx.SALES).isPayPal()).isTrue();
		assertThat(bPartnerEffective.getPaymentRule(SOTrx.PURCHASE).isPayPal()).isTrue();
		assertThat(bPartnerEffective.getInvoiceRule(SOTrx.SALES).isOrderCompletelyDelivered()).isTrue();
		assertThat(bPartnerEffective.getInvoiceRule(SOTrx.PURCHASE).isAfterDelivery()).isTrue();
		assertThat(bPartnerEffective.isAutoInvoice(SOTrx.SALES)).isTrue();
		assertThat(bPartnerEffective.isAutoInvoice(SOTrx.PURCHASE)).isFalse();

		final Incoterms incoterms = bPartnerEffective.getIncoterms(SOTrx.SALES);
		assertThat(incoterms).isNotNull();
		assertThat(IncotermsId.equals(incoterms.getId(), IncotermsId.ofRepoId(5))).isTrue();
		assertThat(incoterms.getName()).isEqualTo("TestIncoterms");
		assertThat(incoterms.getValue()).isEqualTo("TestIncotermsValue");
		assertThat(incoterms.getLocationEffective()).isEqualTo("TestIncotermsLocation");

		final Incoterms poIncoterms = bPartnerEffective.getIncoterms(SOTrx.PURCHASE);
		assertThat(poIncoterms).isNotNull();
		assertThat(IncotermsId.equals(poIncoterms.getId(), IncotermsId.ofRepoId(6))).isTrue();
		assertThat(poIncoterms.getName()).isEqualTo("TestPoIncoterms");
		assertThat(poIncoterms.getValue()).isEqualTo("TestPoIncotermsValue");
		assertThat(poIncoterms.getLocationEffective()).isEqualTo("TestPoIncotermsLocation");
	}

	@Test
	public void getEffectiveValue_childGroupIsUsedTest()
	{
		final BPartnerId bPartnerId = setup()
				.parentBPGroup_PricingSystemId(PricingSystemId.ofRepoId(1))
				.parentBPGroup_poPricingSystemId(PricingSystemId.ofRepoId(2))
				.parentBPGroup_PaymentTermId(PaymentTermId.ofRepoId(3))
				.parentBPGroup_poPaymentTermId(PaymentTermId.ofRepoId(4))
				.parentBPGroup_PaymentRule(PaymentRule.CreditCard)
				.parentBPGroup_poPaymentRule(PaymentRule.CreditCard)
				.parentBPGroup_InvoiceRule(InvoiceRule.AfterDelivery)
				.parentBPGroup_isAutoInvoice(false)
				.parentBPGroup_incoterms(Incoterms.builder()
						.id(IncotermsId.ofRepoId(9))
						.name("TestIncoterms")
						.value("TestIncotermsValue")
						.locationEffective("TestIncotermsLocation")
						.orgId(OrgId.ANY)
						.build())
				.parentBPGroup_poIncoterms(Incoterms.builder()
						.id(IncotermsId.ofRepoId(10))
						.name("TestPoIncoterms")
						.value("TestPoIncotermsValue")
						.locationEffective("TestPoIncotermsLocation")
						.orgId(OrgId.ANY)
						.build())
				.bpGroup_PricingSystemId(PricingSystemId.ofRepoId(5))
				.bpGroup_poPricingSystemId(PricingSystemId.ofRepoId(6))
				.bpGroup_PaymentTermId(PaymentTermId.ofRepoId(7))
				.bpGroup_poPaymentTermId(PaymentTermId.ofRepoId(8))
				.bpGroup_PaymentRule(PaymentRule.PayPal)
				.bpGroup_poPaymentRule(PaymentRule.PayPal)
				.bpGroup_InvoiceRule(InvoiceRule.OrderCompletelyDelivered)
				.bpGroup_isAutoInvoice(true)
				.bpGroup_incoterms(Incoterms.builder()
						.id(IncotermsId.ofRepoId(11))
						.name("TestIncoterms2")
						.value("TestIncotermsValue2")
						.locationEffective("TestIncotermsLocation2")
						.orgId(OrgId.ANY)
						.build())
				.bpGroup_poIncoterms(Incoterms.builder()
						.id(IncotermsId.ofRepoId(12))
						.name("TestPoIncoterms2")
						.value("TestPoIncotermsValue2")
						.locationEffective("TestPoIncotermsLocation2")
						.orgId(OrgId.ANY)
						.build())
				.build();

		final BPartnerEffective bPartnerEffective = bpartnerEffectiveBL.getById(bPartnerId);
		assertThat(PricingSystemId.equals(bPartnerEffective.getPricingSystemId(SOTrx.SALES), PricingSystemId.ofRepoId(5))).isTrue();
		assertThat(PricingSystemId.equals(bPartnerEffective.getPricingSystemId(SOTrx.PURCHASE), PricingSystemId.ofRepoId(6))).isTrue();
		assertThat(PaymentTermId.equals(bPartnerEffective.getPaymentTermId(SOTrx.SALES), PaymentTermId.ofRepoId(7))).isTrue();
		assertThat(PaymentTermId.equals(bPartnerEffective.getPaymentTermId(SOTrx.PURCHASE), PaymentTermId.ofRepoId(8))).isTrue();
		assertThat(bPartnerEffective.getPaymentRule(SOTrx.SALES).isPayPal()).isTrue();
		assertThat(bPartnerEffective.getPaymentRule(SOTrx.PURCHASE).isPayPal()).isTrue();
		assertThat(bPartnerEffective.getInvoiceRule(SOTrx.SALES).isOrderCompletelyDelivered()).isTrue();
		assertThat(bPartnerEffective.getInvoiceRule(SOTrx.PURCHASE).isAfterDelivery()).isTrue();
		assertThat(bPartnerEffective.isAutoInvoice(SOTrx.SALES)).isTrue();
		assertThat(bPartnerEffective.isAutoInvoice(SOTrx.PURCHASE)).isFalse();

		final Incoterms incoterms = bPartnerEffective.getIncoterms(SOTrx.SALES);
		assertThat(incoterms).isNotNull();
		assertThat(IncotermsId.equals(incoterms.getId(), IncotermsId.ofRepoId(11))).isTrue();
		assertThat(incoterms.getName()).isEqualTo("TestIncoterms2");
		assertThat(incoterms.getValue()).isEqualTo("TestIncotermsValue2");
		assertThat(incoterms.getLocationEffective()).isEqualTo("TestIncotermsLocation2");

		final Incoterms poIncoterms = bPartnerEffective.getIncoterms(SOTrx.PURCHASE);
		assertThat(poIncoterms).isNotNull();
		assertThat(IncotermsId.equals(poIncoterms.getId(), IncotermsId.ofRepoId(12))).isTrue();
		assertThat(poIncoterms.getName()).isEqualTo("TestPoIncoterms2");
		assertThat(poIncoterms.getValue()).isEqualTo("TestPoIncotermsValue2");
		assertThat(poIncoterms.getLocationEffective()).isEqualTo("TestPoIncotermsLocation2");
	}

	@Test
	public void getEffectiveValue_partnerIsUsedTest()
	{
		final BPartnerId bPartnerId = setup()
				.parentBPGroup_PricingSystemId(PricingSystemId.ofRepoId(1))
				.parentBPGroup_poPricingSystemId(PricingSystemId.ofRepoId(2))
				.parentBPGroup_PaymentTermId(PaymentTermId.ofRepoId(3))
				.parentBPGroup_poPaymentTermId(PaymentTermId.ofRepoId(4))
				.parentBPGroup_PaymentRule(PaymentRule.CreditCard)
				.parentBPGroup_poPaymentRule(PaymentRule.CreditCard)
				.parentBPGroup_InvoiceRule(InvoiceRule.AfterDelivery)
				.parentBPGroup_isAutoInvoice(false)
				.parentBPGroup_incoterms(Incoterms.builder()
						.id(IncotermsId.ofRepoId(13))
						.name("TestIncoterms")
						.value("TestIncotermsValue")
						.locationEffective("TestIncotermsLocation")
						.orgId(OrgId.ANY)
						.build())
				.parentBPGroup_poIncoterms(Incoterms.builder()
						.id(IncotermsId.ofRepoId(14))
						.name("TestPoIncoterms")
						.value("TestPoIncotermsValue")
						.locationEffective("TestPoIncotermsLocation")
						.orgId(OrgId.ANY)
						.build())
				.bpGroup_PricingSystemId(PricingSystemId.ofRepoId(5))
				.bpGroup_poPricingSystemId(PricingSystemId.ofRepoId(6))
				.bpGroup_PaymentTermId(PaymentTermId.ofRepoId(7))
				.bpGroup_poPaymentTermId(PaymentTermId.ofRepoId(8))
				.bpGroup_PaymentRule(PaymentRule.PayPal)
				.bpGroup_poPaymentRule(PaymentRule.PayPal)
				.bpGroup_InvoiceRule(InvoiceRule.OrderCompletelyDelivered)
				.bpGroup_isAutoInvoice(true)
				.bpGroup_incoterms(Incoterms.builder()
						.id(IncotermsId.ofRepoId(15))
						.name("TestIncoterms2")
						.value("TestIncotermsValue2")
						.locationEffective("TestIncotermsLocation2")
						.orgId(OrgId.ANY)
						.build())
				.bpGroup_poIncoterms(Incoterms.builder()
						.id(IncotermsId.ofRepoId(16))
						.name("TestPoIncoterms2")
						.value("TestPoIncotermsValue2")
						.locationEffective("TestPoIncotermsLocation2")
						.orgId(OrgId.ANY)
						.build())
				.bpartner_PricingSystemId(PricingSystemId.ofRepoId(9))
				.bpartner_poPricingSystemId(PricingSystemId.ofRepoId(10))
				.bpartner_PaymentTermId(PaymentTermId.ofRepoId(11))
				.bpartner_poPaymentTermId(PaymentTermId.ofRepoId(12))
				.bpartner_PaymentRule(PaymentRule.Settlement)
				.bpartner_poPaymentRule(PaymentRule.Settlement)
				.bpartner_InvoiceRule(InvoiceRule.AfterPick)
				.bpartner_poInvoiceRule(InvoiceRule.AfterPick)
				.bpartner_isAutoInvoice(false)
				.bpartner_incoterms(Incoterms.builder()
						.id(IncotermsId.ofRepoId(17))
						.name("TestIncoterms3")
						.value("TestIncotermsValue3")
						.locationEffective("TestIncotermsLocation3")
						.orgId(OrgId.ANY)
						.build())
				.bpartner_poIncoterms(Incoterms.builder()
						.id(IncotermsId.ofRepoId(18))
						.name("TestPoIncoterms3")
						.value("TestPoIncotermsValue3")
						.locationEffective("TestPoIncotermsLocation3")
						.orgId(OrgId.ANY)
						.build())
				.build();

		final BPartnerEffective bPartnerEffective = bpartnerEffectiveBL.getById(bPartnerId);
		assertThat(PricingSystemId.equals(bPartnerEffective.getPricingSystemId(SOTrx.SALES), PricingSystemId.ofRepoId(9))).isTrue();
		assertThat(PricingSystemId.equals(bPartnerEffective.getPricingSystemId(SOTrx.PURCHASE), PricingSystemId.ofRepoId(10))).isTrue();
		assertThat(PaymentTermId.equals(bPartnerEffective.getPaymentTermId(SOTrx.SALES), PaymentTermId.ofRepoId(11))).isTrue();
		assertThat(PaymentTermId.equals(bPartnerEffective.getPaymentTermId(SOTrx.PURCHASE), PaymentTermId.ofRepoId(12))).isTrue();
		assertThat(bPartnerEffective.getPaymentRule(SOTrx.SALES).isSettlement()).isTrue();
		assertThat(bPartnerEffective.getPaymentRule(SOTrx.PURCHASE).isSettlement()).isTrue();
		assertThat(bPartnerEffective.getInvoiceRule(SOTrx.SALES).isAfterPick()).isTrue();
		assertThat(bPartnerEffective.getInvoiceRule(SOTrx.PURCHASE).isAfterPick()).isTrue();
		assertThat(bPartnerEffective.isAutoInvoice(SOTrx.SALES)).isFalse();
		assertThat(bPartnerEffective.isAutoInvoice(SOTrx.PURCHASE)).isFalse();

		final Incoterms incoterms = bPartnerEffective.getIncoterms(SOTrx.SALES);
		assertThat(incoterms).isNotNull();
		assertThat(IncotermsId.equals(incoterms.getId(), IncotermsId.ofRepoId(17))).isTrue();
		assertThat(incoterms.getName()).isEqualTo("TestIncoterms3");
		assertThat(incoterms.getValue()).isEqualTo("TestIncotermsValue3");
		assertThat(incoterms.getLocationEffective()).isEqualTo("TestIncotermsLocation3");

		final Incoterms poIncoterms = bPartnerEffective.getIncoterms(SOTrx.PURCHASE);
		assertThat(poIncoterms).isNotNull();
		assertThat(IncotermsId.equals(poIncoterms.getId(), IncotermsId.ofRepoId(18))).isTrue();
		assertThat(poIncoterms.getName()).isEqualTo("TestPoIncoterms3");
		assertThat(poIncoterms.getValue()).isEqualTo("TestPoIncotermsValue3");
		assertThat(poIncoterms.getLocationEffective()).isEqualTo("TestPoIncotermsLocation3");
	}

	/**
	 * Regression guard: a BP-Group-level InvoiceRule+IsAutoInvoice default must reach
	 * the partner's effective resolution for a sales order when the partner has no own value set.
	 *
	 * Scenario: C_BPartner with null InvoiceRule + null IsAutoInvoice,
	 * assigned to a C_BP_Group that has InvoiceRule=AfterDelivery and IsAutoInvoice='Y'.
	 */
	@Test
	public void getEffectiveValue_bpGroupInvoiceRuleAndIsAutoInvoice_reachesEffectiveForSales()
	{
		final BPartnerId bPartnerId = setup()
				.bpGroup_InvoiceRule(InvoiceRule.AfterDelivery)
				.bpGroup_isAutoInvoice(true)
				.build();

		final BPartnerEffective bPartnerEffective = bpartnerEffectiveBL.getById(bPartnerId);
		assertThat(bPartnerEffective.getInvoiceRule(SOTrx.SALES).isAfterDelivery())
				.as("BP-Group InvoiceRule=AfterDelivery must reach effective sales invoice rule")
				.isTrue();
		assertThat(bPartnerEffective.isAutoInvoice(SOTrx.SALES))
				.as("BP-Group IsAutoInvoice=Y must reach effective sales auto-invoice flag")
				.isTrue();
		assertThat(bPartnerEffective.isAutoInvoice(SOTrx.PURCHASE))
				.as("group IsAutoInvoice=Y must NOT propagate to the purchase side")
				.isFalse();
	}

	@Test
	public void getPurchaseTransportDays_noValueOnBPartner_returns0()
	{
		final I_C_BP_Group bpGroup = InterfaceWrapperHelper.newInstance(I_C_BP_Group.class);
		saveRecord(bpGroup);

		final I_C_BPartner partner = InterfaceWrapperHelper.newInstance(I_C_BPartner.class);
		partner.setC_BP_Group_ID(bpGroup.getC_BP_Group_ID());
		saveRecord(partner);

		assertThat(bpartnerEffectiveBL.getPurchaseTransportDays(BPartnerId.ofRepoId(partner.getC_BPartner_ID()))).isEqualTo(0);
	}

	@Test
	public void getPurchaseTransportDays_valueSetOnBPartner_returnsValue()
	{
		final I_C_BP_Group bpGroup = InterfaceWrapperHelper.newInstance(I_C_BP_Group.class);
		saveRecord(bpGroup);

		final I_C_BPartner partner = InterfaceWrapperHelper.newInstance(I_C_BPartner.class);
		partner.setC_BP_Group_ID(bpGroup.getC_BP_Group_ID());
		partner.setPO_TransportDays(5);
		saveRecord(partner);

		assertThat(bpartnerEffectiveBL.getPurchaseTransportDays(BPartnerId.ofRepoId(partner.getC_BPartner_ID()))).isEqualTo(5);
	}

	// ------- getEffectiveBillBPartner tests -------

	@Test
	public void getEffectiveBillBPartner_partnerWideRelationWinsOverAssociationGroup()
	{
		final I_C_BPartner centralBillingBP = createBPartner(null);
		final I_C_BP_Group assocGroup = InterfaceWrapperHelper.newInstance(I_C_BP_Group.class);
		assocGroup.setIsDeviatingBillBPartner(true);
		assocGroup.setBill_BPartner_ID(centralBillingBP.getC_BPartner_ID());
		saveRecord(assocGroup);

		final I_C_BPartner memberBP = createBPartner(assocGroup);
		final BPartnerLocationId billLocX1 = createLocation(createBPartner(null));
		createBillToRelation(memberBP, null, billLocX1);

		assertBillTo(bpartnerEffectiveBL.getEffectiveBillBPartner(BPartnerId.ofRepoId(memberBP.getC_BPartner_ID())), billLocX1);
	}

	@Test
	public void getEffectiveBillBPartner_associationGroupUsedWhenNoRelation()
	{
		final I_C_BPartner centralBillingBP = createBPartner(null);
		final BPartnerLocationId centralLoc = createLocation(centralBillingBP);

		final I_C_BP_Group assocGroup = InterfaceWrapperHelper.newInstance(I_C_BP_Group.class);
		assocGroup.setIsDeviatingBillBPartner(true);
		assocGroup.setBill_BPartner_ID(centralBillingBP.getC_BPartner_ID());
		assocGroup.setBill_Location_ID(centralLoc.getRepoId());
		saveRecord(assocGroup);

		final I_C_BPartner memberBP = createBPartner(assocGroup);

		assertBillTo(bpartnerEffectiveBL.getEffectiveBillBPartner(BPartnerId.ofRepoId(memberBP.getC_BPartner_ID())), centralLoc);
	}

	@Test
	public void getEffectiveBillBPartner_parentAssociationGroupUsedWhenMemberGroupIsNotAssociation()
	{
		final I_C_BPartner centralBillingBP = createBPartner(null);
		final BPartnerLocationId centralLoc = createLocation(centralBillingBP);

		// parent group is the association
		final I_C_BP_Group parentAssocGroup = InterfaceWrapperHelper.newInstance(I_C_BP_Group.class);
		parentAssocGroup.setIsDeviatingBillBPartner(true);
		parentAssocGroup.setBill_BPartner_ID(centralBillingBP.getC_BPartner_ID());
		parentAssocGroup.setBill_Location_ID(centralLoc.getRepoId());
		saveRecord(parentAssocGroup);

		// member's direct group is NOT an association
		final I_C_BP_Group childGroup = InterfaceWrapperHelper.newInstance(I_C_BP_Group.class);
		childGroup.setIsDeviatingBillBPartner(false);
		childGroup.setParent_BP_Group_ID(parentAssocGroup.getC_BP_Group_ID());
		saveRecord(childGroup);

		final I_C_BPartner memberBP = createBPartner(childGroup);

		assertBillTo(bpartnerEffectiveBL.getEffectiveBillBPartner(BPartnerId.ofRepoId(memberBP.getC_BPartner_ID())), centralLoc);
	}

	@Test
	public void groupBillUserInactive_billUserIdNull()
	{
		final I_C_BPartner centralBillingBP = createBPartner(null);
		final I_AD_User inactiveUser = InterfaceWrapperHelper.newInstance(I_AD_User.class);
		inactiveUser.setC_BPartner_ID(centralBillingBP.getC_BPartner_ID());
		inactiveUser.setName("contactA_inactive");
		inactiveUser.setIsActive(false);
		saveRecord(inactiveUser);
		final I_AD_User activeUser = InterfaceWrapperHelper.newInstance(I_AD_User.class);
		activeUser.setC_BPartner_ID(centralBillingBP.getC_BPartner_ID());
		activeUser.setName("contactB_active");
		saveRecord(activeUser);

		// member group: inactive bill user -> none
		final I_C_BP_Group inactiveGroup = InterfaceWrapperHelper.newInstance(I_C_BP_Group.class);
		inactiveGroup.setIsDeviatingBillBPartner(true);
		inactiveGroup.setBill_BPartner_ID(centralBillingBP.getC_BPartner_ID());
		inactiveGroup.setBill_User_ID(inactiveUser.getAD_User_ID());
		saveRecord(inactiveGroup);
		final I_C_BPartner inactiveMember = createBPartner(inactiveGroup);
		assertThat(bpartnerEffectiveBL.getEffectiveBillBPartner(BPartnerId.ofRepoId(inactiveMember.getC_BPartner_ID())).getBillUserId()).isNull();

		// parent group: inactive bill user -> none
		final I_C_BP_Group inactiveParentGroup = InterfaceWrapperHelper.newInstance(I_C_BP_Group.class);
		inactiveParentGroup.setIsDeviatingBillBPartner(true);
		inactiveParentGroup.setBill_BPartner_ID(centralBillingBP.getC_BPartner_ID());
		inactiveParentGroup.setBill_User_ID(inactiveUser.getAD_User_ID());
		saveRecord(inactiveParentGroup);
		final I_C_BP_Group childOfInactiveParent = InterfaceWrapperHelper.newInstance(I_C_BP_Group.class);
		childOfInactiveParent.setParent_BP_Group_ID(inactiveParentGroup.getC_BP_Group_ID());
		saveRecord(childOfInactiveParent);
		final I_C_BPartner parentMember = createBPartner(childOfInactiveParent);
		assertThat(bpartnerEffectiveBL.getEffectiveBillBPartner(BPartnerId.ofRepoId(parentMember.getC_BPartner_ID())).getBillUserId()).isNull();

		// control: an active bill user is kept
		final I_C_BP_Group activeGroup = InterfaceWrapperHelper.newInstance(I_C_BP_Group.class);
		activeGroup.setIsDeviatingBillBPartner(true);
		activeGroup.setBill_BPartner_ID(centralBillingBP.getC_BPartner_ID());
		activeGroup.setBill_User_ID(activeUser.getAD_User_ID());
		saveRecord(activeGroup);
		final I_C_BPartner activeMember = createBPartner(activeGroup);
		assertThat(bpartnerEffectiveBL.getEffectiveBillBPartner(BPartnerId.ofRepoId(activeMember.getC_BPartner_ID())).getBillUserId())
				.isEqualTo(UserId.ofRepoId(activeUser.getAD_User_ID()));
	}

	@Test
	public void getEffectiveBillBPartner_neitherRelationNorAssociationGroup_returnsNull()
	{
		final I_C_BPartner memberBP = createBPartner(createPlainBPGroup());

		assertThat(bpartnerEffectiveBL.getEffectiveBillBPartner(BPartnerId.ofRepoId(memberBP.getC_BPartner_ID()))).isNull();
	}

	/**
	 * Without a location, only the partner-wide relation ({@code C_BPartner_Location_ID IS NULL}) counts.
	 */
	@Test
	public void getEffectiveBillBPartner_ignoresLocationBoundRelation()
	{
		final I_C_BPartner memberBP = createBPartner(createPlainBPGroup());
		final BPartnerLocationId memberLocA = createLocation(memberBP);
		createBillToRelation(memberBP, memberLocA, createLocation(createBPartner(null)));

		assertThat(bpartnerEffectiveBL.getEffectiveBillBPartner(BPartnerId.ofRepoId(memberBP.getC_BPartner_ID()))).isNull();
	}

	@Test
	public void getEffectiveBillBPartner_usesPartnerWideRelationNextToLocationBoundOne()
	{
		final I_C_BPartner memberBP = createBPartner(createPlainBPGroup());
		final BPartnerLocationId memberLocA = createLocation(memberBP);
		final BPartnerLocationId billLocX1 = createLocation(createBPartner(null));
		final BPartnerLocationId billLocZ1 = createLocation(createBPartner(null));
		createBillToRelation(memberBP, memberLocA, billLocX1);
		createBillToRelation(memberBP, null, billLocZ1);

		assertBillTo(bpartnerEffectiveBL.getEffectiveBillBPartner(BPartnerId.ofRepoId(memberBP.getC_BPartner_ID())), billLocZ1);
	}

	static I_C_BP_Group createPlainBPGroup()
	{
		final I_C_BP_Group plainGroup = InterfaceWrapperHelper.newInstance(I_C_BP_Group.class);
		plainGroup.setIsDeviatingBillBPartner(false);
		saveRecord(plainGroup);
		return plainGroup;
	}

	static I_C_BPartner createBPartner(@Nullable final I_C_BP_Group bpGroup)
	{
		final I_C_BPartner bpartner = InterfaceWrapperHelper.newInstance(I_C_BPartner.class);
		if (bpGroup != null)
		{
			bpartner.setC_BP_Group_ID(bpGroup.getC_BP_Group_ID());
		}
		saveRecord(bpartner);
		return bpartner;
	}

	static BPartnerLocationId createLocation(final I_C_BPartner bpartner)
	{
		final I_C_BPartner_Location location = InterfaceWrapperHelper.newInstance(I_C_BPartner_Location.class);
		location.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		saveRecord(location);
		return BPartnerLocationId.ofRepoId(bpartner.getC_BPartner_ID(), location.getC_BPartner_Location_ID());
	}

	static void createBillToRelation(
			final I_C_BPartner bpartner,
			@Nullable final BPartnerLocationId bpartnerLocationId,
			final BPartnerLocationId billLocationId)
	{
		final I_C_BP_Relation relation = InterfaceWrapperHelper.newInstance(I_C_BP_Relation.class);
		relation.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		relation.setC_BPartner_Location_ID(BPartnerLocationId.toRepoId(bpartnerLocationId));
		relation.setC_BPartnerRelation_ID(billLocationId.getBpartnerId().getRepoId());
		relation.setC_BPartnerRelation_Location_ID(billLocationId.getRepoId());
		relation.setIsBillTo(true);
		relation.setIsActive(true);
		saveRecord(relation);
	}

	static void assertBillTo(@Nullable final BillBPartnerResolution resolution, final BPartnerLocationId expectedBillLocationId)
	{
		assertThat(resolution).isNotNull();
		assertThat(resolution.getBillBPartnerId()).isEqualTo(expectedBillLocationId.getBpartnerId());
		assertThat(resolution.getBillLocationId()).isEqualTo(expectedBillLocationId);
	}

	@Test
	public void getEffectiveValue_deliveryAndFreight()
	{
		final BPartnerId bPartnerId = setup()
				.bpartner_DeliveryRule(DeliveryRule.MANUAL)
				.bpartner_DeliveryViaRule(DeliveryViaRule.Shipper)
				.bpartner_poDeliveryViaRule(DeliveryViaRule.NormalPost)
				.bpartner_FreightCostRule(FreightCostRule.Line)
				.build();

		final BPartnerEffective bPartnerEffective = bpartnerEffectiveBL.getById(bPartnerId);

		// DeliveryRule is sales-only: the getter returns null for purchase so no caller can leak the sales value
		assertThat(bPartnerEffective.getDeliveryRule(SOTrx.SALES)).isEqualTo(DeliveryRule.MANUAL);
		assertThat(bPartnerEffective.getDeliveryRule(SOTrx.PURCHASE)).isNull();

		// DeliveryViaRule has an SO/PO split (DeliveryViaRule vs PO_DeliveryViaRule)
		assertThat(bPartnerEffective.getDeliveryViaRule(SOTrx.SALES)).isEqualTo(DeliveryViaRule.Shipper);
		assertThat(bPartnerEffective.getDeliveryViaRule(SOTrx.PURCHASE)).isEqualTo(DeliveryViaRule.NormalPost);

		// FreightCostRule is not SOTrx-split
		assertThat(bPartnerEffective.getFreightCostRule()).isEqualTo(FreightCostRule.Line);
	}

	@Builder(builderMethodName = "setup", builderClassName = "$SetupBuilder")
	private BPartnerId setupTest(
			@Nullable final PricingSystemId bpartner_PricingSystemId,
			@Nullable final PricingSystemId bpartner_poPricingSystemId,
			@Nullable final PaymentTermId bpartner_PaymentTermId,
			@Nullable final PaymentTermId bpartner_poPaymentTermId,
			@Nullable final PaymentRule bpartner_PaymentRule,
			@Nullable final PaymentRule bpartner_poPaymentRule,
			@Nullable final InvoiceRule bpartner_InvoiceRule,
			@Nullable final InvoiceRule bpartner_poInvoiceRule,
			@Nullable final Boolean bpartner_isAutoInvoice,
			@Nullable final Incoterms bpartner_incoterms,
			@Nullable final Incoterms bpartner_poIncoterms,
			@Nullable final DeliveryRule bpartner_DeliveryRule,
			@Nullable final DeliveryViaRule bpartner_DeliveryViaRule,
			@Nullable final DeliveryViaRule bpartner_poDeliveryViaRule,
			@Nullable final FreightCostRule bpartner_FreightCostRule,
			@Nullable final PricingSystemId bpGroup_PricingSystemId,
			@Nullable final PricingSystemId bpGroup_poPricingSystemId,
			@Nullable final PaymentTermId bpGroup_PaymentTermId,
			@Nullable final PaymentTermId bpGroup_poPaymentTermId,
			@Nullable final PaymentRule bpGroup_PaymentRule,
			@Nullable final PaymentRule bpGroup_poPaymentRule,
			@Nullable final InvoiceRule bpGroup_InvoiceRule,
			@Nullable final Boolean bpGroup_isAutoInvoice,
			@Nullable final Incoterms bpGroup_incoterms,
			@Nullable final Incoterms bpGroup_poIncoterms,
			@Nullable final PricingSystemId parentBPGroup_PricingSystemId,
			@Nullable final PricingSystemId parentBPGroup_poPricingSystemId,
			@Nullable final PaymentTermId parentBPGroup_PaymentTermId,
			@Nullable final PaymentTermId parentBPGroup_poPaymentTermId,
			@Nullable final PaymentRule parentBPGroup_PaymentRule,
			@Nullable final PaymentRule parentBPGroup_poPaymentRule,
			@Nullable final InvoiceRule parentBPGroup_InvoiceRule,
			@Nullable final Boolean parentBPGroup_isAutoInvoice,
			@Nullable final Incoterms parentBPGroup_incoterms,
			@Nullable final Incoterms parentBPGroup_poIncoterms
	)
	{
		final I_C_BP_Group bpGroupParent = InterfaceWrapperHelper.newInstance(I_C_BP_Group.class);
		bpGroupParent.setM_PricingSystem_ID(PricingSystemId.toRepoId(parentBPGroup_PricingSystemId));
		bpGroupParent.setPO_PricingSystem_ID(PricingSystemId.toRepoId(parentBPGroup_poPricingSystemId));
		bpGroupParent.setC_PaymentTerm_ID(PaymentTermId.toRepoId(parentBPGroup_PaymentTermId));
		bpGroupParent.setPO_PaymentTerm_ID(PaymentTermId.toRepoId(parentBPGroup_poPaymentTermId));
		bpGroupParent.setPaymentRule(PaymentRule.toCodeOrNull(parentBPGroup_PaymentRule));
		bpGroupParent.setPaymentRulePO(PaymentRule.toCodeOrNull(parentBPGroup_poPaymentRule));
		bpGroupParent.setInvoiceRule(InvoiceRule.toCodeOrNull(parentBPGroup_InvoiceRule));
		bpGroupParent.setIsAutoInvoice(StringUtils.ofBoolean(parentBPGroup_isAutoInvoice));
		bpGroupParent.setC_Incoterms_ID(createIncoterms(parentBPGroup_incoterms));
		bpGroupParent.setIncotermLocation(extractIncotermsLocation(parentBPGroup_incoterms));
        bpGroupParent.setPO_Incoterms_ID(createIncoterms(parentBPGroup_poIncoterms));
		bpGroupParent.setPO_IncotermLocation(extractIncotermsLocation(parentBPGroup_poIncoterms));
		saveRecord(bpGroupParent);

		final I_C_BP_Group bpGroup = InterfaceWrapperHelper.newInstance(I_C_BP_Group.class);
		bpGroup.setParent_BP_Group_ID(bpGroupParent.getC_BP_Group_ID());
		bpGroup.setM_PricingSystem_ID(PricingSystemId.toRepoId(bpGroup_PricingSystemId));
		bpGroup.setPO_PricingSystem_ID(PricingSystemId.toRepoId(bpGroup_poPricingSystemId));
		bpGroup.setC_PaymentTerm_ID(PaymentTermId.toRepoId(bpGroup_PaymentTermId));
		bpGroup.setPO_PaymentTerm_ID(PaymentTermId.toRepoId(bpGroup_poPaymentTermId));
		bpGroup.setPaymentRule(PaymentRule.toCodeOrNull(bpGroup_PaymentRule));
		bpGroup.setPaymentRulePO(PaymentRule.toCodeOrNull(bpGroup_poPaymentRule));
		bpGroup.setInvoiceRule(InvoiceRule.toCodeOrNull(bpGroup_InvoiceRule));
		bpGroup.setIsAutoInvoice(StringUtils.ofBoolean(bpGroup_isAutoInvoice));
		bpGroup.setC_Incoterms_ID(createIncoterms(bpGroup_incoterms));
		bpGroup.setIncotermLocation(extractIncotermsLocation(bpGroup_incoterms));
		bpGroup.setPO_Incoterms_ID(createIncoterms(bpGroup_poIncoterms));
		bpGroup.setPO_IncotermLocation(extractIncotermsLocation(bpGroup_poIncoterms));
		saveRecord(bpGroup);

		final I_C_BPartner partner = InterfaceWrapperHelper.newInstance(I_C_BPartner.class);
		partner.setC_BP_Group_ID(bpGroup.getC_BP_Group_ID());
		partner.setM_PricingSystem_ID(PricingSystemId.toRepoId(bpartner_PricingSystemId));
		partner.setPO_PricingSystem_ID(PricingSystemId.toRepoId(bpartner_poPricingSystemId));
		partner.setC_PaymentTerm_ID(PaymentTermId.toRepoId(bpartner_PaymentTermId));
		partner.setPO_PaymentTerm_ID(PaymentTermId.toRepoId(bpartner_poPaymentTermId));
		partner.setPaymentRule(PaymentRule.toCodeOrNull(bpartner_PaymentRule));
		partner.setPaymentRulePO(PaymentRule.toCodeOrNull(bpartner_poPaymentRule));
		partner.setInvoiceRule(InvoiceRule.toCodeOrNull(bpartner_InvoiceRule));
		partner.setPO_InvoiceRule(InvoiceRule.toCodeOrNull(bpartner_poInvoiceRule));
		partner.setIsAutoInvoice(StringUtils.ofBoolean(bpartner_isAutoInvoice));
		partner.setC_Incoterms_Customer_ID(createIncoterms(bpartner_incoterms));
		partner.setIncotermLocation(extractIncotermsLocation(bpartner_incoterms));
		partner.setC_Incoterms_Vendor_ID(createIncoterms(bpartner_poIncoterms));
		partner.setPO_IncotermLocation(extractIncotermsLocation(bpartner_poIncoterms));
		partner.setDeliveryRule(DeliveryRule.toCodeOrNull(bpartner_DeliveryRule));
		partner.setDeliveryViaRule(DeliveryViaRule.toCodeOrNull(bpartner_DeliveryViaRule));
		partner.setPO_DeliveryViaRule(DeliveryViaRule.toCodeOrNull(bpartner_poDeliveryViaRule));
		partner.setFreightCostRule(FreightCostRule.toCodeOrNull(bpartner_FreightCostRule));
		saveRecord(partner);

		return BPartnerId.ofRepoId(partner.getC_BPartner_ID());
	}

	private int createIncoterms(@Nullable final Incoterms incoterms)
	{
		if (incoterms == null) {return IncotermsId.toRepoId(null);}

		final I_C_Incoterms incotermsRecord = InterfaceWrapperHelper.newInstance(I_C_Incoterms.class);
		incotermsRecord.setC_Incoterms_ID(incoterms.getId().getRepoId());
		incotermsRecord.setName(incoterms.getName());
		incotermsRecord.setValue(incoterms.getValue());
		incotermsRecord.setDefaultLocation(incoterms.getDefaultLocation());
		incotermsRecord.setIsDefault(incoterms.isDefault());
		saveRecord(incotermsRecord);

		return incotermsRecord.getC_Incoterms_ID();
	}

	@Test
	public void getPurchaseTransportDaysIfSet_columnSet_returnsValue()
	{
		final BPartnerId vendorId = createVendor(5);
		assertThat(bpartnerEffectiveBL.getPurchaseTransportDaysIfSet(vendorId)).contains(5);
	}

	@Test
	public void getPurchaseTransportDaysIfSet_columnNotSet_returnsEmpty()
	{
		final BPartnerId vendorId = createVendor(null);
		assertThat(bpartnerEffectiveBL.getPurchaseTransportDaysIfSet(vendorId)).isEmpty();
	}

	/**
	 * Guards the zero-boundary at the BL layer: an explicit {@code PO_TransportDays = 0} on
	 * the vendor must surface as {@code Optional.of(0)}, not collapse to {@code Optional.empty()}.
	 * If the DAO's {@code InterfaceWrapperHelper.isNull} check regresses (e.g. POJOWrapper starts
	 * treating int-zero as null), the candidate handler's three-tier chain would silently
	 * fall through to {@code PP_Product_Planning.DeliveryTime_Promised} instead of using the
	 * explicitly-configured 0 — a behavioural regression.
	 */
	@Test
	public void getPurchaseTransportDaysIfSet_columnSetToZero_returnsZero()
	{
		final BPartnerId vendorId = createVendor(0);
		assertThat(bpartnerEffectiveBL.getPurchaseTransportDaysIfSet(vendorId)).contains(0);
	}

	private BPartnerId createVendor(final Integer poTransportDays)
	{
		final I_C_BP_Group bpGroup = InterfaceWrapperHelper.newInstance(I_C_BP_Group.class);
		saveRecord(bpGroup);

		final I_C_BPartner vendor = InterfaceWrapperHelper.newInstance(I_C_BPartner.class);
		vendor.setC_BP_Group_ID(bpGroup.getC_BP_Group_ID());
		if (poTransportDays != null)
		{
			vendor.setPO_TransportDays(poTransportDays);
		}
		saveRecord(vendor);
		return BPartnerId.ofRepoId(vendor.getC_BPartner_ID());
	}

	@Nullable
	private String extractIncotermsLocation(@Nullable final Incoterms incoterms)
	{
		return incoterms != null ? incoterms.getLocationEffective() : null;
	}
}
