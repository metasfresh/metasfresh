package de.metas.frontend_testing.masterdata.bpartner;

import com.google.common.collect.ImmutableMap;
import de.metas.bpartner.BPGroupId;
import de.metas.bpartner.BPartnerId;
import de.metas.currency.CurrencyCode;
import de.metas.currency.CurrencyRepository;
import de.metas.document.DocSubType;
import de.metas.document.DocTypeId;
import de.metas.currency.impl.PlainCurrencyDAO;
import de.metas.frontend_testing.masterdata.Identifier;
import de.metas.frontend_testing.masterdata.MasterdataContext;
import de.metas.pricing.pricelist.PriceListVersionRepository;
import de.metas.util.Services;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_BP_BankAccount;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_DocType;
import org.compiere.model.I_M_PricingSystem;
import org.compiere.model.X_C_DocType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/*
 * #%L
 * de.metas.frontend-testing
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

public class CreateBPartnerCommandTest
{
	private CurrencyRepository currencyRepository;
	private MasterdataContext context;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		currencyRepository = new CurrencyRepository();
		context = new MasterdataContext();
	}

	@Test
	public void execute_withCustomerBPartner_shouldCreateCustomerRecord()
	{
		// given
		final JsonCreateBPartnerRequest request = JsonCreateBPartnerRequest.builder()
				.bpartnerCode("CUST_001")
				.name("Customer One")
				.isCustomer(true)
				.isVendor(false)
				.build();

		final CreateBPartnerCommand command = CreateBPartnerCommand.builder()
				.currencyRepository(currencyRepository)
				.priceListVersionRepository(new PriceListVersionRepository())
				.context(context)
				.request(request)
				.identifier("customer1")
				.build();

		// when
		final JsonCreateBPartnerResponse response = command.execute();

		// then
		assertThat(response).isNotNull();
		assertThat(response.getId()).isNotNull();
		assertThat(response.getBpartnerCode()).isEqualTo("CUST_001");

		// Verify database record
		final I_C_BPartner bpartner = InterfaceWrapperHelper.load(response.getId(), I_C_BPartner.class);
		assertThat(bpartner).isNotNull();
		assertThat(bpartner.getValue()).isEqualTo("CUST_001");
		assertThat(bpartner.getName()).isEqualTo("Customer One");
		assertThat(bpartner.isCustomer()).isTrue();
		assertThat(bpartner.isVendor()).isFalse();
		assertThat(bpartner.isCompany()).isTrue();
		assertThat(bpartner.getM_PricingSystem_ID()).isGreaterThan(0); // Sales pricing system set
	}

	@Test
	public void execute_withVendorBPartner_shouldCreateVendorRecord()
	{
		// given
		final JsonCreateBPartnerRequest request = JsonCreateBPartnerRequest.builder()
				.bpartnerCode("VEND_001")
				.name("Vendor One")
				.isCustomer(false)
				.isVendor(true)
				.build();

		final CreateBPartnerCommand command = CreateBPartnerCommand.builder()
				.currencyRepository(currencyRepository)
				.priceListVersionRepository(new PriceListVersionRepository())
				.context(context)
				.request(request)
				.identifier("vendor1")
				.build();

		// when
		final JsonCreateBPartnerResponse response = command.execute();

		// then
		assertThat(response).isNotNull();
		assertThat(response.getId()).isNotNull();

		// Verify database record
		final I_C_BPartner bpartner = InterfaceWrapperHelper.load(response.getId(), I_C_BPartner.class);
		assertThat(bpartner).isNotNull();
		assertThat(bpartner.getValue()).isEqualTo("VEND_001");
		assertThat(bpartner.getName()).isEqualTo("Vendor One");
		assertThat(bpartner.isCustomer()).isFalse();
		assertThat(bpartner.isVendor()).isTrue();
		assertThat(bpartner.getPO_PricingSystem_ID()).isGreaterThan(0); // Purchase pricing system set
	}

	@Test
	public void execute_withCustomerAndVendor_shouldCreateBothRoles()
	{
		// given
		final JsonCreateBPartnerRequest request = JsonCreateBPartnerRequest.builder()
				.bpartnerCode("BOTH_001")
				.name("Customer and Vendor")
				.isCustomer(true)
				.isVendor(true)
				.build();

		final CreateBPartnerCommand command = CreateBPartnerCommand.builder()
				.currencyRepository(currencyRepository)
				.priceListVersionRepository(new PriceListVersionRepository())
				.context(context)
				.request(request)
				.identifier("both1")
				.build();

		// when
		final JsonCreateBPartnerResponse response = command.execute();

		// then
		final I_C_BPartner bpartner = InterfaceWrapperHelper.load(response.getId(), I_C_BPartner.class);
		assertThat(bpartner.isCustomer()).isTrue();
		assertThat(bpartner.isVendor()).isTrue();
		assertThat(bpartner.getM_PricingSystem_ID()).isGreaterThan(0); // Sales pricing system
		assertThat(bpartner.getPO_PricingSystem_ID()).isGreaterThan(0); // Purchase pricing system
	}

	@Test
	public void execute_withCustomName_shouldUseCustomName()
	{
		// given
		final JsonCreateBPartnerRequest request = JsonCreateBPartnerRequest.builder()
				.bpartnerCode("BP_002")
				.name("Custom Business Partner Name")
				.isCustomer(true)
				.isVendor(false)
				.build();

		final CreateBPartnerCommand command = CreateBPartnerCommand.builder()
				.currencyRepository(currencyRepository)
				.priceListVersionRepository(new PriceListVersionRepository())
				.context(context)
				.request(request)
				.identifier("bp2")
				.build();

		// when
		final JsonCreateBPartnerResponse response = command.execute();

		// then
		final I_C_BPartner bpartner = InterfaceWrapperHelper.load(response.getId(), I_C_BPartner.class);
		assertThat(bpartner.getValue()).isEqualTo("BP_002");
		assertThat(bpartner.getName()).isEqualTo("Custom Business Partner Name");
		assertThat(bpartner.getCompanyName()).isEqualTo("Custom Business Partner Name");
	}

	@Test
	public void execute_withoutCustomName_shouldUseValueAsName()
	{
		// given
		final JsonCreateBPartnerRequest request = JsonCreateBPartnerRequest.builder()
				.bpartnerCode("BP_003")
				.isCustomer(true)
				.isVendor(false)
				.build();

		final CreateBPartnerCommand command = CreateBPartnerCommand.builder()
				.currencyRepository(currencyRepository)
				.priceListVersionRepository(new PriceListVersionRepository())
				.context(context)
				.request(request)
				.identifier("bp3")
				.build();

		// when
		final JsonCreateBPartnerResponse response = command.execute();

		// then
		final I_C_BPartner bpartner = InterfaceWrapperHelper.load(response.getId(), I_C_BPartner.class);
		assertThat(bpartner.getValue()).isEqualTo("BP_003");
		assertThat(bpartner.getName()).isEqualTo("BP_003");
	}

	@Test
	public void execute_shouldCreateBPartnerLocation()
	{
		// given
		final JsonCreateBPartnerRequest request = JsonCreateBPartnerRequest.builder()
				.bpartnerCode("BP_LOC_001")
				.name("BP with Location")
				.isCustomer(true)
				.isVendor(false)
				.gln("123")
				.build();

		final CreateBPartnerCommand command = CreateBPartnerCommand.builder()
				.currencyRepository(currencyRepository)
				.priceListVersionRepository(new PriceListVersionRepository())
				.context(context)
				.request(request)
				.identifier("bpLoc1")
				.build();

		// when
		final JsonCreateBPartnerResponse response = command.execute();

		// then
		assertThat(response.getBpartnerLocationId()).isNotNull();
		assertThat(response.getGln()).isNotNull();

		// Verify location record exists
		final I_C_BPartner_Location location = InterfaceWrapperHelper.load(
				response.getBpartnerLocationId(),
				I_C_BPartner_Location.class
		);
		assertThat(location).isNotNull();
		assertThat(location.getC_BPartner_ID()).isEqualTo(response.getId().getRepoId());
	}

	@Test
	public void execute_shouldStoreIdentifierInContext()
	{
		// given
		final JsonCreateBPartnerRequest request = JsonCreateBPartnerRequest.builder()
				.bpartnerCode("BP_CTX_001")
				.name("Context Test BP")
				.isCustomer(true)
				.isVendor(false)
				.build();

		final CreateBPartnerCommand command = CreateBPartnerCommand.builder()
				.currencyRepository(currencyRepository)
				.priceListVersionRepository(new PriceListVersionRepository())
				.context(context)
				.request(request)
				.identifier("contextBP")
				.build();

		// when
		final JsonCreateBPartnerResponse response = command.execute();

		// then
		final BPartnerId bpartnerId = context.getId(Identifier.ofString("contextBP"), BPartnerId.class);
		assertThat(bpartnerId).isNotNull();
		assertThat(bpartnerId).isEqualTo(response.getId());
	}

	@Test
	public void execute_shouldCreatePricingSystem()
	{
		// given
		final JsonCreateBPartnerRequest request = JsonCreateBPartnerRequest.builder()
				.bpartnerCode("BP_PS_001")
				.name("BP with Pricing System")
				.isCustomer(true)
				.isVendor(false)
				.build();

		final CreateBPartnerCommand command = CreateBPartnerCommand.builder()
				.currencyRepository(currencyRepository)
				.priceListVersionRepository(new PriceListVersionRepository())
				.context(context)
				.request(request)
				.identifier("bpPS1")
				.build();

		// when
		final JsonCreateBPartnerResponse response = command.execute();

		// then
		final I_C_BPartner bpartner = InterfaceWrapperHelper.load(response.getId(), I_C_BPartner.class);
		final int pricingSystemId = bpartner.getM_PricingSystem_ID();
		assertThat(pricingSystemId).isGreaterThan(0);

		// Verify pricing system exists
		final I_M_PricingSystem pricingSystem = InterfaceWrapperHelper.load(
				pricingSystemId,
				I_M_PricingSystem.class
		);
		assertThat(pricingSystem).isNotNull();
	}

	@Test
	public void execute_withNullIdentifier_shouldGenerateUniqueBPartnerCode()
	{
		// given
		final JsonCreateBPartnerRequest request = JsonCreateBPartnerRequest.builder()
				.isCustomer(true)
				.isVendor(false)
				.build();

		final CreateBPartnerCommand command = CreateBPartnerCommand.builder()
				.currencyRepository(currencyRepository)
				.priceListVersionRepository(new PriceListVersionRepository())
				.context(context)
				.request(request)
				.identifier(null)
				.build();

		// when
		final JsonCreateBPartnerResponse response = command.execute();

		// then
		assertThat(response).isNotNull();
		assertThat(response.getId()).isNotNull();
		assertThat(response.getBpartnerCode()).isNotNull();
		assertThat(response.getBpartnerCode()).startsWith("BP");

		final I_C_BPartner bpartner = InterfaceWrapperHelper.load(response.getId(), I_C_BPartner.class);
		assertThat(bpartner.getValue()).isNotNull();
	}

	@Test
	public void execute_multipleBPartners_shouldCreateUniqueRecords()
	{
		// given
		final JsonCreateBPartnerRequest request1 = JsonCreateBPartnerRequest.builder()
				.bpartnerCode("UNIQUE_001")
				.name("Unique BP 1")
				.isCustomer(true)
				.isVendor(false)
				.build();

		final JsonCreateBPartnerRequest request2 = JsonCreateBPartnerRequest.builder()
				.bpartnerCode("UNIQUE_002")
				.name("Unique BP 2")
				.isCustomer(true)
				.isVendor(false)
				.build();

		// when
		final JsonCreateBPartnerResponse response1 = CreateBPartnerCommand.builder()
				.currencyRepository(currencyRepository)
				.priceListVersionRepository(new PriceListVersionRepository())
				.context(context)
				.request(request1)
				.identifier("unique1")
				.build()
				.execute();

		final JsonCreateBPartnerResponse response2 = CreateBPartnerCommand.builder()
				.currencyRepository(currencyRepository)
				.priceListVersionRepository(new PriceListVersionRepository())
				.context(context)
				.request(request2)
				.identifier("unique2")
				.build()
				.execute();

		// then
		assertThat(response1.getId()).isNotEqualTo(response2.getId());
		assertThat(response1.getBpartnerCode()).isNotEqualTo(response2.getBpartnerCode());

		final I_C_BPartner bp1 = InterfaceWrapperHelper.load(response1.getId(), I_C_BPartner.class);
		final I_C_BPartner bp2 = InterfaceWrapperHelper.load(response2.getId(), I_C_BPartner.class);
		assertThat(bp1.getValue()).isEqualTo("UNIQUE_001");
		assertThat(bp2.getValue()).isEqualTo("UNIQUE_002");
	}

	@Test
	public void execute_withBpGroup_shouldAssignThatGroup()
	{
		// given: a BP group registered in the context under an identifier
		final BPGroupId groupId = BPGroupId.ofRepoId(1000007);
		context.putIdentifier(Identifier.ofString("grpA"), groupId);

		final JsonCreateBPartnerRequest request = JsonCreateBPartnerRequest.builder()
				.bpartnerCode("BP_GRP_001")
				.isCustomer(true)
				.bpGroup(Identifier.ofString("grpA"))
				.build();

		// when
		final JsonCreateBPartnerResponse response = CreateBPartnerCommand.builder()
				.currencyRepository(currencyRepository)
				.priceListVersionRepository(new PriceListVersionRepository())
				.context(context)
				.request(request)
				.identifier("bpGrp1")
				.build()
				.execute();

		// then
		final I_C_BPartner bpartner = InterfaceWrapperHelper.load(response.getId(), I_C_BPartner.class);
		assertThat(bpartner.getC_BP_Group_ID()).isEqualTo(groupId.getRepoId());
	}

	@Test
	public void execute_withoutBpGroup_shouldKeepTheStandardGroup()
	{
		final JsonCreateBPartnerResponse response = CreateBPartnerCommand.builder()
				.currencyRepository(currencyRepository)
				.priceListVersionRepository(new PriceListVersionRepository())
				.context(context)
				.request(JsonCreateBPartnerRequest.builder().bpartnerCode("BP_GRP_002").isCustomer(true).build())
				.identifier("bpGrp2")
				.build()
				.execute();

		final I_C_BPartner bpartner = InterfaceWrapperHelper.load(response.getId(), I_C_BPartner.class);
		assertThat(bpartner.getC_BP_Group_ID()).isEqualTo(BPGroupId.STANDARD.getRepoId());
	}

	@Test
	public void execute_withOrderDocSubType_shouldSetPartnerOrderType()
	{
		// given: a sales order doc type of sub-type "PR" (prepay order), org '*'
		final I_C_DocType prepayType = InterfaceWrapperHelper.newInstance(I_C_DocType.class);
		InterfaceWrapperHelper.setValue(prepayType, I_C_DocType.COLUMNNAME_AD_Client_ID, MasterdataContext.CLIENT_ID.getRepoId());
		prepayType.setAD_Org_ID(0);
		prepayType.setName("Prepay order");
		prepayType.setDocBaseType(X_C_DocType.DOCBASETYPE_SalesOrder);
		prepayType.setDocSubType(X_C_DocType.DOCSUBTYPE_PrepayOrder);
		prepayType.setIsSOTrx(true);
		InterfaceWrapperHelper.saveRecord(prepayType);

		final JsonCreateBPartnerRequest request = JsonCreateBPartnerRequest.builder()
				.bpartnerCode("BP_DT_001")
				.isCustomer(true)
				.orderDocSubType(DocSubType.PrepayOrder)
				.build();

		// when
		final JsonCreateBPartnerResponse response = CreateBPartnerCommand.builder()
				.currencyRepository(currencyRepository)
				.priceListVersionRepository(new PriceListVersionRepository())
				.context(context)
				.request(request)
				.identifier("bpDt1")
				.build()
				.execute();

		// then
		final I_C_BPartner bpartner = InterfaceWrapperHelper.load(response.getId(), I_C_BPartner.class);
		assertThat(DocTypeId.ofRepoIdOrNull(bpartner.getSO_DocTypeTarget_ID())).isEqualTo(DocTypeId.ofRepoId(prepayType.getC_DocType_ID()));
	}

	@Test
	public void execute_withoutOrderDocSubType_shouldLeavePartnerOrderTypeEmpty()
	{
		final JsonCreateBPartnerResponse response = CreateBPartnerCommand.builder()
				.currencyRepository(currencyRepository)
				.priceListVersionRepository(new PriceListVersionRepository())
				.context(context)
				.request(JsonCreateBPartnerRequest.builder().bpartnerCode("BP_DT_002").isCustomer(true).build())
				.identifier("bpDt2")
				.build()
				.execute();

		final I_C_BPartner bpartner = InterfaceWrapperHelper.load(response.getId(), I_C_BPartner.class);
		assertThat(DocTypeId.ofRepoIdOrNull(bpartner.getSO_DocTypeTarget_ID())).isNull();
	}

	@Test
	public void execute_withBankAccountWithoutName_shouldUseIbanAsName()
	{
		// given: a bank account request with only an IBAN, as e.g. buyer-vat-id-field.spec.js sends it
		PlainCurrencyDAO.createCurrency(CurrencyCode.EUR);
		final JsonCreateBPartnerRequest request = JsonCreateBPartnerRequest.builder()
				.bpartnerCode("BP_BANK_001")
				.isVendor(true)
				.bankAccounts(ImmutableMap.of("bank1", JsonBankAccountRequest.builder().iban("DE89370400440532013000").build()))
				.build();

		// when
		final JsonCreateBPartnerResponse response = newCommand(request, "bpBank1").execute();

		// then: the account has a caption, so it can be picked in bank-account dropdowns
		final I_C_BP_BankAccount bankAccount = retrieveSingleBankAccount(response.getId());
		assertThat(bankAccount.getIBAN()).isEqualTo("DE89370400440532013000");
		assertThat(bankAccount.getName()).isEqualTo("DE89370400440532013000");
	}

	@Test
	public void execute_withBankAccountWithName_shouldUseThatName()
	{
		// given
		PlainCurrencyDAO.createCurrency(CurrencyCode.EUR);
		final JsonCreateBPartnerRequest request = JsonCreateBPartnerRequest.builder()
				.bpartnerCode("BP_BANK_002")
				.isVendor(true)
				.bankAccounts(ImmutableMap.of("bank1", JsonBankAccountRequest.builder().iban("DE89370400440532013000").name("Seller Bank").build()))
				.build();

		// when
		final JsonCreateBPartnerResponse response = newCommand(request, "bpBank2").execute();

		// then
		final I_C_BP_BankAccount bankAccount = retrieveSingleBankAccount(response.getId());
		assertThat(bankAccount.getIBAN()).isEqualTo("DE89370400440532013000");
		assertThat(bankAccount.getName()).isEqualTo("Seller Bank");
	}

	private CreateBPartnerCommand newCommand(final JsonCreateBPartnerRequest request, final String identifier)
	{
		return CreateBPartnerCommand.builder()
				.currencyRepository(currencyRepository)
				.priceListVersionRepository(new PriceListVersionRepository())
				.context(context)
				.request(request)
				.identifier(identifier)
				.build();
	}

	private static I_C_BP_BankAccount retrieveSingleBankAccount(final BPartnerId bpartnerId)
	{
		return Services.get(IQueryBL.class).createQueryBuilder(I_C_BP_BankAccount.class)
				.addEqualsFilter(I_C_BP_BankAccount.COLUMNNAME_C_BPartner_ID, bpartnerId)
				.create()
				.firstOnlyNotNull(I_C_BP_BankAccount.class);
	}
}
