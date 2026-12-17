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

package de.metas.handlingunits.inventory.impl;

import de.metas.business.BusinessTestHelper;
import de.metas.document.engine.DocStatus;
import de.metas.handlingunits.AbstractHUTestWithSampling;
import de.metas.handlingunits.allocation.IHUContextProcessor;
import de.metas.handlingunits.allocation.impl.HUProducerDestination;
import de.metas.handlingunits.attribute.storage.IAttributeStorage;
import de.metas.handlingunits.attribute.weightable.IWeightable;
import de.metas.handlingunits.attribute.weightable.Weightables;
import de.metas.handlingunits.hutransaction.IHUTrxBL;
import de.metas.handlingunits.inventory.InventoryService;
import de.metas.handlingunits.inventory.InventoryTestHelper;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_Item;
import de.metas.handlingunits.model.I_M_HU_PI;
import de.metas.handlingunits.model.I_M_HU_PI_Attribute;
import de.metas.handlingunits.model.I_M_Inventory;
import de.metas.handlingunits.model.I_M_InventoryLine;
import de.metas.handlingunits.model.X_M_HU;
import de.metas.handlingunits.model.X_M_HU_Item;
import de.metas.handlingunits.model.X_M_HU_PI_Version;
import de.metas.inventory.HUAggregationType;
import de.metas.inventory.InventoryDocSubType;
import de.metas.organization.OrgId;
import de.metas.product.ProductId;
import de.metas.util.Services;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.mm.attributes.AttributeId;
import org.adempiere.mm.attributes.AttributeSetInstanceId;
import org.adempiere.mm.attributes.api.IAttributeSetInstanceBL;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_M_Attribute;
import org.compiere.model.I_M_AttributeSetInstance;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Warehouse;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import javax.annotation.Nullable;
import java.math.BigDecimal;

import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.save;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Weight attribute setups that the cucumber database does not have: the inventory line's attribute set also carries {@code WeightTareAdjust},
 * {@code WeightGross} has a transfer strategy,
 * or another attribute has the transfer strategy of {@code WeightNet}. Also each part of the condition for reversals. The common setups are covered by {@code inventoryHUWeight.feature}.
 * <p>
 * The HU has 120 pieces with 0.600 kg net and 0.615 kg gross each.
 */
class SyncInventoryQtyToHUsCommandWeightTest extends AbstractHUTestWithSampling
{
	private InventoryService inventoryService;
	private ITrxManager trxManager;
	private IHUTrxBL huTrxBL;
	private IAttributeSetInstanceBL attributeSetInstanceBL;
	private I_M_Product product;
	private OrgId orgId;

	@Override
	protected void afterInitialize()
	{
		inventoryService = InventoryService.newInstanceForUnitTesting();
		trxManager = Services.get(ITrxManager.class);
		huTrxBL = Services.get(IHUTrxBL.class);
		attributeSetInstanceBL = Services.get(IAttributeSetInstanceBL.class);
		orgId = AdempiereTestHelper.createOrgWithTimeZone();

		product = BusinessTestHelper.createProduct("product", uomKg);
		product.setWeight(new BigDecimal("0.600"));
		product.setGrossWeight(new BigDecimal("0.615"));
		product.setGrossWeight_UOM_ID(uomKg.getC_UOM_ID());
		save(product);

		final I_M_Warehouse warehouse = load(defaultLocatorId.getWarehouseId(), I_M_Warehouse.class);
		warehouse.setValue("warehouse");
		warehouse.setName("warehouse");
		save(warehouse);

		setUseInASI(helper.attr_WeightNet);
		setUseInASI(helper.attr_WeightTare);
		setUseInASI(helper.attr_WeightGross);
	}

	@ParameterizedTest(name = "120 to {0}, WeightTareAdjust of the line: {1}")
	@CsvSource({
			// qtyCount, lineTareAdjust, net, gross
			"0,   , 0,  2",
			"0,   5, 0,  2",
			"90,  , 54, 57.35",
			"90,  5, 54, 57.35",
			"150, , 90, 94.25",
			"150, 0, 90, 94.25",
			"150, 5, 90, 94.25",
	})
	void weightTareAdjustOfTheHUIsKept(final String qtyCount, @Nullable final String lineTareAdjust, final String expectedNet, final String expectedGross)
	{
		setUseInASI(helper.attr_WeightTareAdjust);
		setSameTransferStrategy(helper.attr_WeightTareAdjust, helper.attr_LotNumber);

		final I_M_HU hu = createHU();
		setTareAdjust(hu, "2");
		final int lineAsiId = createASI(lineTareAdjust);

		final I_M_InventoryLine countLine = count(hu, "120", qtyCount, lineAsiId, null);
		assertWeights(hu, expectedNet, expectedGross, "2");

		count(hu, qtyCount, "120", lineAsiId, countLine);
		assertWeights(hu, "72", "75.8", "2");
	}

	@ParameterizedTest(name = "120 to {0}")
	@CsvSource({
			// qtyCount, net, gross
			"90,  54, 55.35",
			"150, 90, 92.25",
	})
	void weightGrossWithTransferStrategyIsMovedOnce(final String qtyCount, final String expectedNet, final String expectedGross)
	{
		setSameTransferStrategy(helper.attr_WeightGross, helper.attr_WeightNet);

		final I_M_HU hu = createHU();
		final int lineAsiId = createASI(null);

		final I_M_InventoryLine countLine = count(hu, "120", qtyCount, lineAsiId, null);
		assertWeights(hu, expectedNet, expectedGross, "0");

		count(hu, qtyCount, "120", lineAsiId, countLine);
		assertWeights(hu, "72", "73.8", "0");
	}

	/**
	 * An inventory that was completed when lowering an HU still moved the weight to the line, additionally to taking it out of the HU.
	 */
	@ParameterizedTest(name = "120 to {0}")
	@CsvSource({
			// qtyCount, HU: net, tare, line: net, tare
			"90,  36, 0.9,  18, 0.45",
			"60,  0,  0,    36, 0.9",
			"0,  -72, -1.8, 72, 1.8",
	})
	void reversalGivesBackTheWeightThatTheCountMovedToTheLine(final String qtyCount, final String huNet, final String huTare, final String lineNet, final String lineTare)
	{
		final I_M_HU hu = createHU();
		final int lineAsiId = createASI(null);
		final I_M_InventoryLine countLine = count(hu, "120", qtyCount, lineAsiId, null);

		setWeights(hu, huNet, huTare);
		addWeightToASI(lineAsiId, helper.attr_WeightNet, lineNet);
		addWeightToASI(lineAsiId, helper.attr_WeightTare, lineTare);

		count(hu, qtyCount, "120", lineAsiId, countLine);
		assertWeights(hu, "72", "73.8", "0");
	}

	/**
	 * Known limit: if the weight of the HU was corrected after such a count, the line still holds the weight, and the reversal adds it on top: 90 = 72 + 18.
	 */
	@Test
	void reversalAddsTheWeightOfTheLineToAnHUWhoseWeightWasCorrected()
	{
		final I_M_HU hu = createHU();
		final int lineAsiId = createASI(null);
		final I_M_InventoryLine countLine = count(hu, "120", "90", lineAsiId, null);
		setWeights(hu, "54", "1.35");
		addWeightToASI(lineAsiId, helper.attr_WeightNet, "18");
		addWeightToASI(lineAsiId, helper.attr_WeightTare, "0.45");

		count(hu, "90", "120", lineAsiId, countLine);
		assertWeights(hu, "90", "92.25", "0");
	}

	/**
	 * Only a reversal gives the weight of the line to the HU, a normal count does not.
	 */
	@Test
	void countingHigherDoesNotAddTheWeightOfTheLine()
	{
		final I_M_HU hu = createHU();
		final int lineAsiId = createASI(null);
		addWeightToASI(lineAsiId, helper.attr_WeightNet, "45");

		count(hu, "120", "150", lineAsiId, null);
		assertWeights(hu, "90", "92.25", "0");
	}

	/**
	 * Only a reversal that raises the qty of the HU gives the weight of the line to the HU, a reversal that lowers it must not move any weight.
	 */
	@Test
	void reversalThatLowersTheQtyDoesNotMoveTheWeightOfTheLine()
	{
		final I_M_HU hu = createHU();
		final int lineAsiId = createASI(null);
		final I_M_InventoryLine countLine = count(hu, "120", "150", lineAsiId, null);
		addWeightToASI(lineAsiId, helper.attr_WeightNet, "45");

		count(hu, "150", "120", lineAsiId, countLine);
		assertWeights(hu, "72", "73.8", "0");
	}

	/**
	 * Only the weights are excluded from the transfer: another attribute with the same transfer strategy as {@code WeightNet} is still split by quantity.
	 */
	@Test
	void otherAttributeWithTheTransferStrategyOfWeightNetIsStillTransferred()
	{
		setUseInASI(helper.attr_QualityDiscountPercent);
		setSameTransferStrategy(helper.attr_QualityDiscountPercent, helper.attr_WeightNet);

		final I_M_HU hu = createHU();
		final IAttributeStorage huAttributes = getAttributeStorage(hu);
		huAttributes.setSaveOnChange(true);
		huAttributes.setValue(helper.attr_QualityDiscountPercent, new BigDecimal("12"));
		huAttributes.saveChangesIfNeeded();

		final int lineAsiId = createASI(null);
		final I_M_InventoryLine countLine = count(hu, "120", "90", lineAsiId, null);
		assertThat(getAttributeStorage(hu).getValueAsBigDecimal(helper.attr_QualityDiscountPercent)).isEqualByComparingTo("9");

		count(hu, "90", "120", lineAsiId, countLine);
		assertThat(getAttributeStorage(hu).getValueAsBigDecimal(helper.attr_QualityDiscountPercent)).isEqualByComparingTo("12");
		assertWeights(hu, "72", "73.8", "0");
	}

	/**
	 * The HU keeps its own weight per piece. The weight of the product is used only if the HU cannot tell its own.
	 */
	@Nested
	class HUWithItsOwnWeight
	{
		@ParameterizedTest(name = "HU with net {0}, tare {1}: 120 to {2}")
		@CsvSource({
				// HU before: net, tare, qtyCount, counted: net, gross, reversed: net, gross
				"75, 1.8, 90,  56.25, 57.6,  75, 76.8",
				"75, 1.8, 150, 93.75, 96,    75, 76.8",
				"75, 1.8, 0,   3,     3,     75, 76.8",
				"60, 1.8, 10,  5,     5.15,  60, 61.8", // the weight of 110 pieces of the product is 66 kg, more than the HU has
				"72, 0,   90,  54,    54,    72, 72",
		})
		void keepsItsWeightPerPiece(
				final String huNet,
				final String huTare,
				final String qtyCount,
				final String netCounted,
				final String grossCounted,
				final String netReversed,
				final String grossReversed)
		{
			final I_M_HU hu = createHU();
			setWeights(hu, huNet, huTare);
			final int lineAsiId = createASI(null);

			final I_M_InventoryLine countLine = count(hu, "120", qtyCount, lineAsiId, null);
			assertWeights(hu, netCounted, grossCounted, "0");

			count(hu, qtyCount, "120", lineAsiId, countLine);
			assertWeights(hu, netReversed, grossReversed, "0");
		}

		/**
		 * A weight of zero means that the weight is not known, so none is calculated, not even by the reversal. A negative weight is an error and becomes zero.
		 */
		@ParameterizedTest(name = "HU with net {0}, tare {1}: 120 to {2}")
		@CsvSource({
				// HU before: net, tare, qtyCount, gross counted, gross reversed
				"0,   0,   90,  0,    0",
				"0,   1.8, 90,  1.35, 1.8",
				"0,   0,   150, 0,    0",
				"0,   0,   0,   0,    0",
				"0,   1.8, 0,   0,    1.8",
				"-18, 1.8, 90,  1.35, 1.8",
				"-18, 1.8, 150, 2.25, 1.8",
				"-18, 1.8, 0,   0,    1.8",
		})
		void missingWeightStaysMissing(final String huNet, final String huTare, final String qtyCount, final String grossCounted, final String grossReversed)
		{
			final I_M_HU hu = createHU();
			setWeights(hu, huNet, huTare);
			final int lineAsiId = createASI(null);

			final I_M_InventoryLine countLine = count(hu, "120", qtyCount, lineAsiId, null);
			assertWeights(hu, "0", grossCounted, "0");

			count(hu, qtyCount, "120", lineAsiId, countLine);
			assertWeights(hu, "0", grossReversed, "0");
		}

		/**
		 * Only the weight after the reversal is checked: which weight the destroyed HU shows meanwhile is not specified.
		 */
		@Test
		void reversingACountToZeroGivesBackTheWeightOfAnHULighterThanItsProductWeight()
		{
			final I_M_HU hu = createHU();
			setWeights(hu, "60", "1.8");
			final int lineAsiId = createASI(null);

			final I_M_InventoryLine countLine = count(hu, "120", "0", lineAsiId, null);
			assertThat(load(hu.getM_HU_ID(), I_M_HU.class).getHUStatus()).isEqualTo(X_M_HU.HUSTATUS_Destroyed);

			count(hu, "0", "120", lineAsiId, countLine);
			assertWeights(hu, "60", "61.8", "0");
		}

		/**
		 * The carton has another HU with 60 pieces, 36 kg net and 0.9 kg tare.
		 */
		@ParameterizedTest(name = "HU with net {0} in a carton: 120 to {1}")
		@CsvSource({
				// HU before: net, qtyCount, carton counted: net, HU reversed: net, gross
				"75,  0,  36,    75, 76.8",
				"72,  0,  36,    72, 73.8",
				"10,  0,  36,    10, 11.8",
				"0,   0,  36,    0,  1.8",
				"75,  90, 92.25, 75, 76.8",
				"0,   90, 36,    0,  1.8",
		})
		void insideCarton(final String huNet, final String qtyCount, final String cartonNetCounted, final String netReversed, final String grossReversed)
		{
			final I_M_HU carton = createCarton("60");
			final I_M_HU hu = createHU();
			setWeights(hu, huNet, "1.8");
			moveToCarton(hu, carton);
			assertThat(getWeightNet(carton)).as("WeightNet of the carton before").isEqualByComparingTo(new BigDecimal(huNet).add(new BigDecimal("36")));
			final int lineAsiId = createASI(null);

			final I_M_InventoryLine countLine = count(hu, "120", qtyCount, lineAsiId, null);
			final IWeightable cartonWeights = Weightables.wrap(getAttributeStorage(carton));
			assertThat(cartonWeights.getWeightNet()).as("WeightNet of the carton").isEqualByComparingTo(cartonNetCounted);
			assertThat(cartonWeights.getWeightGross()).as("WeightGross of the carton").isEqualByComparingTo(cartonWeights.getWeightNet().add(cartonWeights.getWeightTareTotal()));

			count(hu, qtyCount, "120", lineAsiId, countLine);
			assertWeights(hu, netReversed, grossReversed, "0");
		}

		/**
		 * The HU has also 50 pieces of another product with 0.2 kg each, so its weight does not tell the weight per piece of the counted product.
		 */
		@ParameterizedTest(name = "HU with two products and net {0}: 120 to {1}")
		@CsvSource({
				// HU before: net, qtyCount, counted: net, reversed: net
				"82,  60,  46,  82",
				"82,  180, 118, 82",
				"82,  0,   10,  82",
				"0,   60,  0,   0",
				"0,   0,   0,   0",
				"-18, 60,  0,   0",
		})
		void withTwoProducts(final String huNet, final String qtyCount, final String netCounted, final String netReversed)
		{
			final I_M_Product otherProduct = BusinessTestHelper.createProduct("otherProduct", uomKg);
			otherProduct.setWeight(new BigDecimal("0.2"));
			save(otherProduct);

			final I_M_HU hu = createHU();
			final int lineAsiId = createASI(null);
			count(otherProduct, hu, "0", "50", lineAsiId, null);
			assertThat(getWeightNet(hu)).as("WeightNet of both products").isEqualByComparingTo("82");
			setWeights(hu, huNet, "1.8");

			final I_M_InventoryLine countLine = count(hu, "120", qtyCount, lineAsiId, null);
			assertThat(load(hu.getM_HU_ID(), I_M_HU.class).getHUStatus()).isEqualTo(X_M_HU.HUSTATUS_Active);
			assertThat(getWeightNet(hu)).as("WeightNet counted").isEqualByComparingTo(netCounted);

			count(hu, qtyCount, "120", lineAsiId, countLine);
			assertThat(getWeightNet(hu)).as("WeightNet reversed").isEqualByComparingTo(netReversed);
		}

		private I_M_HU createCarton(final String qty)
		{
			final I_M_HU_PI cartonPI = helper.createHUDefinition("carton", X_M_HU_PI_Version.HU_UNITTYPE_TransportUnit);
			helper.assignProduct(helper.createHU_PI_Item_Material(cartonPI), ProductId.ofRepoId(product.getM_Product_ID()), new BigDecimal("500"), uomKg);

			final HUProducerDestination producer = HUProducerDestination.of(cartonPI);
			producer.setLocatorId(defaultLocatorId);
			producer.setHUStatus(X_M_HU.HUSTATUS_Active);
			helper.load(producer, ProductId.ofRepoId(product.getM_Product_ID()), new BigDecimal(qty), uomKg);
			return producer.getSingleCreatedHU().orElseThrow(() -> new IllegalStateException("no carton"));
		}

		private void moveToCarton(final I_M_HU hu, final I_M_HU carton)
		{
			final I_M_HU_Item cartonItem = POJOLookupMap.get().getFirstOnly(I_M_HU_Item.class,
					item -> item.getM_HU_ID() == carton.getM_HU_ID() && X_M_HU_Item.ITEMTYPE_Material.equals(item.getItemType()));
			huTrxBL.createHUContextProcessorExecutor(helper.createMutableHUContextOutOfTransaction())
					.run(huContext -> {
						huTrxBL.setParentHU(huContext, cartonItem, load(hu.getM_HU_ID(), I_M_HU.class));
						return IHUContextProcessor.NULL_RESULT;
					});
		}

		private BigDecimal getWeightNet(final I_M_HU hu)
		{
			return Weightables.wrap(getAttributeStorage(hu)).getWeightNet();
		}
	}

	private I_M_HU_PI_Attribute getPIAttribute(final I_M_Attribute attribute)
	{
		return POJOLookupMap.get().getFirstOnly(I_M_HU_PI_Attribute.class, piAttribute -> piAttribute.getM_Attribute_ID() == attribute.getM_Attribute_ID());
	}

	private void setUseInASI(final I_M_Attribute attribute)
	{
		final I_M_HU_PI_Attribute piAttribute = getPIAttribute(attribute);
		piAttribute.setUseInASI(true);
		save(piAttribute);
	}

	private void setSameTransferStrategy(final I_M_Attribute attribute, final I_M_Attribute attributeFrom)
	{
		final I_M_HU_PI_Attribute piAttribute = getPIAttribute(attribute);
		piAttribute.setHU_TansferStrategy_JavaClass_ID(getPIAttribute(attributeFrom).getHU_TansferStrategy_JavaClass_ID());
		save(piAttribute);
	}

	private I_M_HU createHU()
	{
		final HUProducerDestination producer = HUProducerDestination.ofVirtualPI();
		producer.setLocatorId(defaultLocatorId);
		producer.setHUStatus(X_M_HU.HUSTATUS_Active);
		helper.load(producer, ProductId.ofRepoId(product.getM_Product_ID()), new BigDecimal("120"), uomKg);
		return producer.getSingleCreatedHU().orElseThrow(() -> new IllegalStateException("no HU"));
	}

	private void setTareAdjust(final I_M_HU hu, final String tareAdjust)
	{
		final IAttributeStorage huAttributes = getAttributeStorage(hu);
		huAttributes.setSaveOnChange(true);
		final IWeightable weightable = Weightables.wrap(huAttributes);
		final BigDecimal weightNet = weightable.getWeightNet();
		huAttributes.setValue(Weightables.ATTR_WeightTareAdjust, new BigDecimal(tareAdjust));
		weightable.setWeightGross(weightNet.add(weightable.getWeightTareTotal()));
		huAttributes.saveChangesIfNeeded();
		assertWeights(hu, "72", "75.8", tareAdjust);
	}

	private void setWeights(final I_M_HU hu, final String net, final String tare)
	{
		final IAttributeStorage huAttributes = getAttributeStorage(hu);
		huAttributes.setSaveOnChange(true);
		huAttributes.setValue(Weightables.ATTR_WeightTare, new BigDecimal(tare));
		huAttributes.setValue(Weightables.ATTR_WeightNet, new BigDecimal(net));
		huAttributes.saveChangesIfNeeded();
	}

	private int createASI(@Nullable final String weightTareAdjust)
	{
		final I_M_AttributeSetInstance asi = newInstance(I_M_AttributeSetInstance.class);
		save(asi);

		if (weightTareAdjust != null)
		{
			addWeightToASI(asi.getM_AttributeSetInstance_ID(), helper.attr_WeightTareAdjust, weightTareAdjust);
		}

		return asi.getM_AttributeSetInstance_ID();
	}

	private void addWeightToASI(final int asiId, final I_M_Attribute attribute, final String weight)
	{
		final AttributeSetInstanceId id = AttributeSetInstanceId.ofRepoId(asiId);
		final AttributeId attributeId = AttributeId.ofRepoId(attribute.getM_Attribute_ID());
		attributeSetInstanceBL.setAttributeInstanceValue(id, attributeId, new BigDecimal(weight));
	}

	private I_M_InventoryLine count(
			final I_M_HU hu,
			final String qtyBook,
			final String qtyCount,
			final int asiId,
			@Nullable final I_M_InventoryLine reversalOf)
	{
		return count(product, hu, qtyBook, qtyCount, asiId, reversalOf);
	}

	private I_M_InventoryLine count(
			final I_M_Product countedProduct,
			final I_M_HU hu,
			final String qtyBook,
			final String qtyCount,
			final int asiId,
			@Nullable final I_M_InventoryLine reversalOf)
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
		line.setM_Product_ID(countedProduct.getM_Product_ID());
		line.setC_UOM_ID(uomKg.getC_UOM_ID());
		line.setM_Locator_ID(defaultLocatorId.getRepoId());
		line.setM_AttributeSetInstance_ID(asiId);
		line.setHUAggregationType(HUAggregationType.SINGLE_HU.getCode());
		line.setM_HU_ID(hu.getM_HU_ID());
		line.setQtyBook(new BigDecimal(qtyBook));
		line.setQtyCount(new BigDecimal(qtyCount));
		line.setIsCounted(true);
		if (reversalOf != null)
		{
			line.setReversalLine_ID(reversalOf.getM_InventoryLine_ID());
		}
		save(line);

		trxManager.runInThreadInheritedTrx(() -> inventoryService.syncToHUs(inventory));
		return line;
	}

	private IAttributeStorage getAttributeStorage(final I_M_HU hu)
	{
		return helper.createMutableHUContextOutOfTransaction()
				.getHUAttributeStorageFactory()
				.getAttributeStorage(load(hu.getM_HU_ID(), I_M_HU.class));
	}

	private void assertWeights(final I_M_HU hu, final String expectedNet, final String expectedGross, final String expectedTareAdjust)
	{
		final IWeightable weightable = Weightables.wrap(getAttributeStorage(hu));
		assertThat(weightable.getWeightNet()).as("WeightNet").isEqualByComparingTo(expectedNet);
		assertThat(weightable.getWeightGross()).as("WeightGross").isEqualByComparingTo(expectedGross);
		assertThat(weightable.getWeightTareAdjust()).as("WeightTareAdjust").isEqualByComparingTo(expectedTareAdjust);
	}
}
