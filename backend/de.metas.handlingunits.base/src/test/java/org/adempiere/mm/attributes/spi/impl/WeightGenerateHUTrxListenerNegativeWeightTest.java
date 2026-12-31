/*
 * #%L
 * de.metas.handlingunits.base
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

package org.adempiere.mm.attributes.spi.impl;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxy;
import ch.qos.logback.core.read.ListAppender;
import de.metas.business.BusinessTestHelper;
import de.metas.document.engine.DocStatus;
import de.metas.handlingunits.AbstractHUTestWithSampling;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.allocation.impl.HUProducerDestination;
import de.metas.handlingunits.attribute.storage.IAttributeStorage;
import de.metas.handlingunits.attribute.weightable.Weightables;
import de.metas.handlingunits.inventory.InventoryService;
import de.metas.handlingunits.inventory.InventoryTestHelper;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_Inventory;
import de.metas.handlingunits.model.I_M_InventoryLine;
import de.metas.handlingunits.model.X_M_HU;
import de.metas.inventory.HUAggregationType;
import de.metas.inventory.InventoryDocSubType;
import de.metas.organization.OrgId;
import de.metas.product.ProductId;
import de.metas.util.Services;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Warehouse;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;

import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.save;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The HU has 120 pieces, a piece weighs 0.600 kg according to the product.
 * <p>
 * Test level: JUnit for the message text and the boundary cases of the weight. That an {@code AD_Issue} row is saved is covered on the database
 * by {@code inventoryHUWeightNegative.feature}, which repeats two of the cases (60 kg to 10 pieces, 72 kg to 90 pieces).
 */
class WeightGenerateHUTrxListenerNegativeWeightTest extends AbstractHUTestWithSampling
{
	private Logger logger;
	private ListAppender<ILoggingEvent> logAppender;
	private InventoryService inventoryService;
	private IHandlingUnitsBL handlingUnitsBL;
	private ITrxManager trxManager;
	private I_M_Product product;
	private OrgId orgId;

	@Override
	protected void afterInitialize()
	{
		logger = (Logger)LoggerFactory.getLogger(WeightGenerateHUTrxListener.class);
		logAppender = new ListAppender<>();
		logAppender.start();
		logger.addAppender(logAppender);

		inventoryService = InventoryService.newInstanceForUnitTesting();
		handlingUnitsBL = Services.get(IHandlingUnitsBL.class);
		trxManager = Services.get(ITrxManager.class);
		orgId = AdempiereTestHelper.createOrgWithTimeZone();

		product = BusinessTestHelper.createProduct("product", uomKg);
		product.setWeight(new BigDecimal("0.600"));
		save(product);

		final I_M_Warehouse warehouse = load(defaultLocatorId.getWarehouseId(), I_M_Warehouse.class);
		warehouse.setValue("warehouse");
		warehouse.setName("warehouse");
		save(warehouse);
	}

	@AfterEach
	void detachLogAppender()
	{
		logger.detachAppender(logAppender);
	}

	@Test
	void logsHUAndInventoryLineWithStackTrace_andTheInventoryIsStillBooked()
	{
		final I_M_HU hu = createHU("60");

		final I_M_InventoryLine line = count(hu, "10");

		assertThat(handlingUnitsBL.getStorageFactory().getStorage(hu).getQty(ProductId.ofRepoId(product.getM_Product_ID()), uomKg)).isEqualByComparingTo("10");

		assertThat(logAppender.list).hasSize(1);
		final ILoggingEvent event = logAppender.list.get(0);
		assertThat(event.getLevel()).as("only an error creates an AD_Issue").isEqualTo(Level.ERROR);
		assertThat(event.getFormattedMessage()).isEqualTo("WeightNet of M_HU_ID=" + hu.getM_HU_ID()
				+ ", M_Product_ID=" + product.getM_Product_ID()
				+ " falls from 60.000 to -6.000000, because of AD_Table_ID=" + InterfaceWrapperHelper.getTableId(I_M_InventoryLine.class)
				+ ", Record_ID=" + line.getM_InventoryLine_ID());
		assertThat(((ThrowableProxy)event.getThrowableProxy()).getThrowable().getStackTrace())
				.extracting(StackTraceElement::getClassName)
				.contains(InventoryService.class.getName());
	}

	/**
	 * The case of production: the HU has 0 kg stored, although it holds 120 pieces.
	 */
	@Test
	void logsTheError_whenTheStoredWeightIsZeroAndTheCountIsLower()
	{
		final I_M_HU hu = createHU("0");

		final I_M_InventoryLine line = count(hu, "90");

		assertThat(logAppender.list).hasSize(1);
		final ILoggingEvent event = logAppender.list.get(0);
		assertThat(event.getLevel()).isEqualTo(Level.ERROR);
		assertThat(event.getFormattedMessage()).isEqualTo("WeightNet of M_HU_ID=" + hu.getM_HU_ID()
				+ ", M_Product_ID=" + product.getM_Product_ID()
				+ " falls from 0.000 to -18.000000, because of AD_Table_ID=" + InterfaceWrapperHelper.getTableId(I_M_InventoryLine.class)
				+ ", Record_ID=" + line.getM_InventoryLine_ID());
	}

	@ParameterizedTest(name = "HU with {0} kg, 120 to {1}")
	@CsvSource({
			// weightNet, qtyCount
			"72,  90",
			"72,  0",
			"72,  150",
			"60,  20", // 0 kg left
			"0,   150",
			"-18, 90", // was negative before
			"60,  0", // emptied HU
	})
	void logsNothing_whenTheWeightDoesNotFallBelowZero(final String weightNet, final String qtyCount)
	{
		count(createHU(weightNet), qtyCount);

		assertThat(logAppender.list).isEmpty();
	}

	private I_M_HU createHU(final String weightNet)
	{
		final HUProducerDestination producer = HUProducerDestination.ofVirtualPI();
		producer.setLocatorId(defaultLocatorId);
		producer.setHUStatus(X_M_HU.HUSTATUS_Active);
		helper.load(producer, ProductId.ofRepoId(product.getM_Product_ID()), new BigDecimal("120"), uomKg);
		final I_M_HU hu = producer.getSingleCreatedHU().orElseThrow(() -> new IllegalStateException("no HU"));

		final IAttributeStorage huAttributes = helper.createMutableHUContextOutOfTransaction()
				.getHUAttributeStorageFactory()
				.getAttributeStorage(hu);
		huAttributes.setSaveOnChange(true);
		Weightables.wrap(huAttributes).setWeightNet(new BigDecimal(weightNet));
		return hu;
	}

	private I_M_InventoryLine count(final I_M_HU hu, final String qtyCount)
	{
		final I_M_Inventory inventory = newInstance(I_M_Inventory.class);
		inventory.setAD_Org_ID(orgId.getRepoId());
		inventory.setC_DocType_ID(InventoryTestHelper.createDocType(InventoryDocSubType.SingleHUInventory.toDocBaseAndSubType()).getRepoId());
		inventory.setM_Warehouse_ID(defaultLocatorId.getWarehouseId().getRepoId());
		inventory.setMovementDate(TimeUtil.getDay(2026, 4, 29));
		inventory.setDocStatus(DocStatus.Drafted.getCode());
		save(inventory);

		final I_M_InventoryLine line = newInstance(I_M_InventoryLine.class);
		line.setAD_Org_ID(orgId.getRepoId());
		line.setM_Inventory_ID(inventory.getM_Inventory_ID());
		line.setM_Product_ID(product.getM_Product_ID());
		line.setC_UOM_ID(uomKg.getC_UOM_ID());
		line.setM_Locator_ID(defaultLocatorId.getRepoId());
		line.setHUAggregationType(HUAggregationType.SINGLE_HU.getCode());
		line.setM_HU_ID(hu.getM_HU_ID());
		line.setQtyBook(new BigDecimal("120"));
		line.setQtyCount(new BigDecimal(qtyCount));
		line.setIsCounted(true);
		save(line);

		trxManager.runInThreadInheritedTrx(() -> inventoryService.syncToHUs(inventory));
		return line;
	}
}
