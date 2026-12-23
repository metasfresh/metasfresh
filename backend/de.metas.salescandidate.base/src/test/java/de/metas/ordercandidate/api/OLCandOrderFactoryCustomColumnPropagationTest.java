/*
 * #%L
 * de.metas.salescandidate.base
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

package de.metas.ordercandidate.api;

import de.metas.bpartner.BPartnerContactId;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.common.util.time.SystemTime;
import de.metas.document.location.DocumentLocation;
import de.metas.externalsystem.ExternalSystemId;
import de.metas.externalsystem.model.I_ExternalSystem;
import de.metas.greeting.GreetingRepository;
import de.metas.location.CountryId;
import de.metas.location.LocationId;
import de.metas.order.compensationGroup.OrderGroupRepository;
import de.metas.order.compensationGroup.calibration.CompensationGroupCalibrationService;
import de.metas.ordercandidate.api.impl.OLCandBL;
import de.metas.ordercandidate.location.adapter.OLCandDocumentLocationAdapterFactory;
import de.metas.ordercandidate.model.I_C_OLCand;
import de.metas.ordercandidate.spi.NullOLCandListener;
import de.metas.product.ProductId;
import de.metas.product.ProductType;
import de.metas.uom.X12DE355;
import lombok.NonNull;
import org.adempiere.ad.persistence.custom_columns.CustomColumnService;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.ad.wrapper.POJOWrapper;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.assertj.core.api.Assertions;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_AD_Column;
import org.compiere.model.I_AD_Table;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_C_BP_Group;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Country;
import org.compiere.model.I_C_Location;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Product;
import org.compiere.model.X_C_BPartner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.util.Optional;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.newInstanceOutOfTrx;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;

/**
 * Tests that {@link OLCandOrderFactory} copies columns flagged IsRestAPICustomColumn='Y'
 * from C_OLCand to the created C_Order (header) and C_OrderLine (line).
 */
class OLCandOrderFactoryCustomColumnPropagationTest
{
	/** Column that should propagate to C_Order (header). */
	private static final String HEADER_COL = "TestHeaderCustomCol";
	/** Column that should propagate to C_OrderLine (line). */
	private static final String LINE_COL = "TestLineCustomCol";
	/** Kommission text: custom column on C_OLCand and C_OrderLine, must reach the order line only. */
	private static final String END_CUSTOMER_REFERENCE_COL = "EndCustomerReference";

	private CountryId countryDE;
	private I_C_UOM uomKg;
	private ProductId productId;
	private ExternalSystemId externalSystemId;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();

		SpringContextHolder.registerJUnitBean(new GreetingRepository());
		OrderGroupRepository.newInstanceForUnitTesting();
		CompensationGroupCalibrationService.newInstanceForUnitTesting();
		SpringContextHolder.registerJUnitBean(new OLCandValidatorService(
				new OLCandSPIRegistry(Optional.empty(), Optional.empty(), Optional.empty())));

		// registers IOLCandBL under the interface key consumers resolve via Services.get(IOLCandBL.class)
		OLCandBL.newInstanceForUnitTesting();

		// Register the custom columns as real AD_Column entries (IsRestAPICustomColumn='Y') so the REAL
		// CustomColumnRepository (querying via IQueryBL) picks them up — no stub needed:
		// HEADER_COL is custom on C_OLCand + C_Order; LINE_COL is custom on C_OLCand + C_OrderLine.
		final int olCandTableId = createADTable(I_C_OLCand.Table_Name);
		final int orderTableId = createADTable(I_C_Order.Table_Name);
		final int orderLineTableId = createADTable(I_C_OrderLine.Table_Name);
		createCustomColumn(olCandTableId, HEADER_COL);
		createCustomColumn(olCandTableId, LINE_COL);
		createCustomColumn(orderTableId, HEADER_COL);
		createCustomColumn(orderLineTableId, LINE_COL);
		createCustomColumn(olCandTableId, END_CUSTOMER_REFERENCE_COL);
		createCustomColumn(orderLineTableId, END_CUSTOMER_REFERENCE_COL);
		CustomColumnService.newInstanceForUnitTesting();

		countryDE = createCountry("DE", "@A1@ @CO@");
		uomKg = createUomKg();
		productId = createProduct("product");
		externalSystemId = createExternalSystem();
	}

	@Test
	void headerCustomColumnPropagatedToOrder()
	{
		// Given: an OLCand that carries HEADER_COL = "hdrValue" and LINE_COL = "lineValue"
		final DocumentLocation docLocation = createDocumentLocation(countryDE, "testAddr");
		final I_C_OLCand olCandRecord = newOLCandRecord(docLocation);

		// Pre-load custom column values directly into the POJO wrapper
		POJOWrapper.getWrapper(olCandRecord).setValue(HEADER_COL, "hdrValue");
		POJOWrapper.getWrapper(olCandRecord).setValue(LINE_COL, "lineValue");

		saveRecord(olCandRecord);
		final OLCand olCand = new OLCandFactory().toOLCand(olCandRecord);

		// When
		final OLCandOrderFactory factory = createFactory();
		factory.addOLCand(olCand);

		// Then: header column is on the C_Order
		final I_C_Order order = factory.getOrder();
		Assertions.assertThat(order).isNotNull();
		final Object actualHeaderValue = POJOWrapper.getWrapper(order).getValue(HEADER_COL, Object.class);
		Assertions.assertThat(actualHeaderValue)
				.as("HEADER_COL should have been propagated to C_Order")
				.isEqualTo("hdrValue");
	}

	@Test
	void lineCustomColumnPropagatedToOrderLine()
	{
		// Given: an OLCand that carries LINE_COL = "lineValue"
		final DocumentLocation docLocation = createDocumentLocation(countryDE, "testAddr2");
		final I_C_OLCand olCandRecord = newOLCandRecord(docLocation);

		POJOWrapper.getWrapper(olCandRecord).setValue(HEADER_COL, "hdrValue");
		POJOWrapper.getWrapper(olCandRecord).setValue(LINE_COL, "lineValue");

		saveRecord(olCandRecord);
		final OLCand olCand = new OLCandFactory().toOLCand(olCandRecord);

		// When
		final OLCandOrderFactory factory = createFactory();
		factory.addOLCand(olCand);
		factory.closeCurrentOrderLine();

		// Then: an order was created
		final I_C_Order order = factory.getOrder();
		Assertions.assertThat(order).isNotNull();

		// The created order line was saved into the in-memory store; retrieve it via POJOLookupMap.
		final I_C_OrderLine savedLine = POJOLookupMap.get()
				.getFirstOnly(I_C_OrderLine.class, ol -> true);

		Assertions.assertThat(savedLine).isNotNull();
		final Object actualLineValue = POJOWrapper.getWrapper(savedLine).getValue(LINE_COL, Object.class);
		Assertions.assertThat(actualLineValue)
				.as("LINE_COL should have been propagated to C_OrderLine")
				.isEqualTo("lineValue");
	}

	@Test
	void endCustomerReferencePropagatedToOrderLine_descriptionStaysEmpty()
	{
		// Given: an OLCand that carries EndCustomerReference = "Muster"
		final DocumentLocation docLocation = createDocumentLocation(countryDE, "testAddr3");
		final I_C_OLCand olCandRecord = newOLCandRecord(docLocation);
		POJOWrapper.getWrapper(olCandRecord).setValue(END_CUSTOMER_REFERENCE_COL, "Muster");
		saveRecord(olCandRecord);
		final OLCand olCand = new OLCandFactory().toOLCand(olCandRecord);

		// When
		final OLCandOrderFactory factory = createFactory();
		factory.addOLCand(olCand);
		factory.closeCurrentOrderLine();

		// Then: the order line carries the text in EndCustomerReference; it is not written into Description (the factory sets no Description, so the line's stays empty)
		final I_C_OrderLine savedLine = POJOLookupMap.get()
				.getFirstOnly(I_C_OrderLine.class, ol -> true);
		Assertions.assertThat(savedLine).isNotNull();
		Assertions.assertThat(POJOWrapper.getWrapper(savedLine).getValue(END_CUSTOMER_REFERENCE_COL, Object.class))
				.as("EndCustomerReference should have been propagated to C_OrderLine")
				.isEqualTo("Muster");
		Assertions.assertThat(savedLine.getDescription())
				.as("the end customer reference must not be written into Description")
				.isNullOrEmpty();
	}

	// ---- helpers ----

	private I_C_OLCand newOLCandRecord(final DocumentLocation location)
	{
		final I_C_OLCand record = InterfaceWrapperHelper.newInstance(I_C_OLCand.class);
		OLCandDocumentLocationAdapterFactory
				.bpartnerLocationAdapter(record).setFrom(location);
		record.setExternalSystem_ID(externalSystemId.getRepoId());
		record.setM_Product_ID(productId.getRepoId());
		record.setC_UOM_ID(uomKg.getC_UOM_ID());
		record.setApplySalesRepFrom(AssignSalesRepRule.CandidateFirst.getCode());
		record.setDateCandidate(SystemTime.asTimestamp());
		return record;
	}

	private OLCandOrderFactory createFactory()
	{
		return OLCandOrderFactory.builder()
				.orderDefaults(OLCandOrderDefaults.builder().build())
				.olCandProcessorId(111)
				.olCandListeners(NullOLCandListener.instance)
				.build();
	}

	private I_C_UOM createUomKg()
	{
		final I_C_UOM uom = newInstanceOutOfTrx(I_C_UOM.class);
		uom.setName(X12DE355.KILOGRAM.getCode());
		uom.setUOMSymbol(X12DE355.KILOGRAM.getCode());
		uom.setX12DE355(X12DE355.KILOGRAM.getCode());
		saveRecord(uom);
		return uom;
	}

	private ExternalSystemId createExternalSystem()
	{
		final I_ExternalSystem externalSystem = newInstanceOutOfTrx(I_ExternalSystem.class);
		externalSystem.setValue("test");
		externalSystem.setName("test");
		saveRecord(externalSystem);
		return ExternalSystemId.ofRepoId(externalSystem.getExternalSystem_ID());
	}

	private ProductId createProduct(@NonNull final String name)
	{
		final I_M_Product product = newInstanceOutOfTrx(I_M_Product.class);
		POJOWrapper.setInstanceName(product, name);
		product.setValue(name);
		product.setName(name);
		product.setC_UOM_ID(uomKg.getC_UOM_ID());
		product.setProductType(ProductType.Item.getCode());
		product.setIsStocked(true);
		saveRecord(product);
		return ProductId.ofRepoId(product.getM_Product_ID());
	}

	private CountryId createCountry(@NonNull final String countryCode, final String addressFormat)
	{
		final I_C_Country record = newInstance(I_C_Country.class);
		record.setCountryCode(countryCode);
		record.setName(countryCode);
		record.setDisplaySequence(addressFormat);
		record.setDisplaySequenceLocal(addressFormat);
		POJOWrapper.setInstanceName(record, countryCode);
		saveRecord(record);
		return CountryId.ofRepoId(record.getC_Country_ID());
	}

	private LocationId createLocation(@NonNull final CountryId countryId, @Nullable final String address1)
	{
		final I_C_Location record = newInstance(I_C_Location.class);
		record.setC_Country_ID(countryId.getRepoId());
		record.setAddress1(address1);
		saveRecord(record);
		return LocationId.ofRepoId(record.getC_Location_ID());
	}

	private DocumentLocation createDocumentLocation(@NonNull final CountryId countryId, @Nullable final String address1)
	{
		final I_C_BP_Group bpGroup = InterfaceWrapperHelper.newInstance(I_C_BP_Group.class);
		bpGroup.setName("bpGroup");
		bpGroup.setValue("bpGroupValue");
		InterfaceWrapperHelper.saveRecord(bpGroup);

		final I_C_BPartner bpartner = InterfaceWrapperHelper.newInstance(I_C_BPartner.class);
		bpartner.setInvoiceRule(X_C_BPartner.INVOICERULE_AfterDelivery);
		bpartner.setPO_InvoiceRule(X_C_BPartner.INVOICERULE_AfterDelivery);
		bpartner.setPaymentRule(X_C_BPartner.PAYMENTRULE_Cash);
		bpartner.setPaymentRulePO(X_C_BPartner.PAYMENTRULE_Cash);
		bpartner.setC_BP_Group_ID(bpGroup.getC_BP_Group_ID());
		InterfaceWrapperHelper.saveRecord(bpartner);

		final I_C_BPartner_Location bpLocation = newInstance(I_C_BPartner_Location.class);
		bpLocation.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		bpLocation.setC_Location_ID(createLocation(countryId, address1).getRepoId());
		InterfaceWrapperHelper.saveRecord(bpLocation);

		final I_AD_User user = InterfaceWrapperHelper.newInstance(I_AD_User.class);
		user.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		InterfaceWrapperHelper.saveRecord(user);

		return DocumentLocation.builder()
				.bpartnerId(BPartnerId.ofRepoId(bpLocation.getC_BPartner_ID()))
				.bpartnerLocationId(BPartnerLocationId.ofRepoId(bpLocation.getC_BPartner_ID(), bpLocation.getC_BPartner_Location_ID()))
				.locationId(LocationId.ofRepoId(bpLocation.getC_Location_ID()))
				.contactId(BPartnerContactId.ofRepoId(user.getC_BPartner_ID(), user.getAD_User_ID()))
				.build();
	}

	private int createADTable(@NonNull final String tableName)
	{
		final I_AD_Table table = newInstanceOutOfTrx(I_AD_Table.class);
		table.setTableName(tableName);
		table.setName(tableName);
		table.setEntityType("D");
		table.setIsActive(true);
		saveRecord(table);
		return table.getAD_Table_ID();
	}

	private void createCustomColumn(final int adTableId, @NonNull final String columnName)
	{
		final I_AD_Column column = newInstanceOutOfTrx(I_AD_Column.class);
		column.setAD_Table_ID(adTableId);
		column.setColumnName(columnName);
		column.setName(columnName);
		column.setIsActive(true);
		column.setIsRestAPICustomColumn(true);
		saveRecord(column);
	}
}
