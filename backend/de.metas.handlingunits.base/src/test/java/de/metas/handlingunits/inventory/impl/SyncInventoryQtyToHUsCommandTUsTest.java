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

import com.google.common.collect.ImmutableList;
import de.metas.bpartner.BPartnerId;
import de.metas.business.BusinessTestHelper;
import de.metas.document.engine.DocStatus;
import de.metas.handlingunits.AbstractHUTestWithSampling;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.IHandlingUnitsDAO;
import de.metas.handlingunits.IMutableHUContext;
import de.metas.handlingunits.allocation.IHUProducerAllocationDestination;
import de.metas.handlingunits.allocation.impl.AllocationUtils;
import de.metas.handlingunits.allocation.impl.HULoader;
import de.metas.handlingunits.allocation.impl.HUProducerDestination;
import de.metas.handlingunits.allocation.transfer.impl.LUTUProducerDestination;
import de.metas.handlingunits.attribute.storage.IAttributeStorage;
import de.metas.handlingunits.attribute.strategy.impl.CopyHUAttributeTransferStrategy;
import de.metas.handlingunits.attribute.weightable.Weightables;
import de.metas.handlingunits.inventory.InventoryService;
import de.metas.handlingunits.inventory.InventoryTestHelper;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_Item;
import de.metas.handlingunits.model.I_M_HU_PI;
import de.metas.handlingunits.model.I_M_HU_PI_Item;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.handlingunits.model.I_M_HU_Trace;
import de.metas.handlingunits.model.I_M_HU_Trx_Hdr;
import de.metas.handlingunits.model.I_M_HU_Trx_Line;
import de.metas.handlingunits.model.I_M_Inventory;
import de.metas.handlingunits.model.I_M_InventoryLine;
import de.metas.handlingunits.model.I_QRCode_Configuration;
import de.metas.handlingunits.model.X_M_HU;
import de.metas.handlingunits.model.X_M_HU_Item;
import de.metas.handlingunits.model.X_M_HU_PI_Version;
import de.metas.handlingunits.qrcodes.interceptor.M_HU;
import de.metas.handlingunits.qrcodes.model.HUQRCode;
import de.metas.handlingunits.qrcodes.service.HUQRCodesService;
import de.metas.handlingunits.test.misc.builders.HUPIAttributeBuilder;
import de.metas.handlingunits.trace.HUAccessService;
import de.metas.handlingunits.trace.HUTraceEventsService;
import de.metas.handlingunits.trace.HUTraceRepository;
import de.metas.inventory.HUAggregationType;
import de.metas.inventory.InventoryDocSubType;
import de.metas.material.planning.ddorder.DistributionNetworkRepository;
import de.metas.organization.OrgId;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.CreateUOMConversionRequest;
import de.metas.uom.UomId;
import de.metas.util.Check;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.ad.modelvalidator.IModelInterceptorRegistry;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.mm.attributes.AttributeCode;
import org.adempiere.mm.attributes.AttributesTestHelper;
import org.adempiere.mm.attributes.api.AttributeConstants;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_MovementLine;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Warehouse;
import org.compiere.model.X_C_UOM;
import org.compiere.model.X_M_Attribute;
import org.compiere.util.TimeUtil;
import org.eevolution.model.I_DD_NetworkDistributionLine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.save;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Counting a pallet keeps the pieces per TU at the capacity of the packing instruction and changes the number of TUs.
 * <p>
 * Pallets are written like this, parts are joined by {@code " + "}:
 * <ul>
 * <li>{@code [25x10]}: a group (aggregated HU) of 25 TUs with 10 pieces each
 * <li>{@code [76=1152]}: a group of 76 TUs with 1152 pieces in total, i.e. an uneven number of pieces per TU
 * <li>{@code 2x5}: two separate TUs with 5 pieces each
 * <li>suffix {@code boxB}: the TUs have the packing instruction "box B" (6 per TU) instead of "box A"
 * <li>suffix {@code lotA}, {@code lotB}..: the lot number of the TUs
 * </ul>
 * An expected pallet without any group is compared by TUs in total, no matter if they are grouped or separate.
 */
class SyncInventoryQtyToHUsCommandTUsTest extends AbstractHUTestWithSampling
{
	private static final String INFINITE = "infinite";
	private static final String TAG_BoxB = "boxB";
	private static final BigDecimal WEIGHT_PER_PIECE = new BigDecimal("0.5");
	private static final Timestamp BEST_BEFORE_DATE = TimeUtil.getDay(2027, 3, 31);

	/**
	 * Attributes that identify one single TU, so they may never be copied to another one.
	 */
	private static final ImmutableList<AttributeCode> IDENTIFIERS = ImmutableList.of(
			AttributeConstants.ATTR_SSCC18_Value,
			AttributeConstants.ATTR_SerialNo,
			AttributeConstants.ATTR_GRAI);

	/**
	 * Which HUs have their {@code M_HU_PI_Item_Product_ID} set
	 */
	private enum Link
	{
		NONE, PALLET, PALLET_AND_TUS
	}

	private IHandlingUnitsBL handlingUnitsBL;
	private IHandlingUnitsDAO handlingUnitsDAO;
	private ITrxManager trxManager;
	private InventoryService inventoryService;
	private OrgId orgId;

	private I_C_UOM uom;
	private ProductId productId;
	private BigDecimal productWeight;

	private I_M_HU_PI piPallet;
	private Box boxA;
	private Box boxB;

	@Value
	private static class Box
	{
		I_M_HU_PI pi;
		I_M_HU_PI_Item palletItem;
		I_M_HU_PI_Item_Product capacity;
	}

	@Override
	protected void afterInitialize()
	{
		SpringContextHolder.registerJUnitBean(new DistributionNetworkRepository());

		handlingUnitsBL = Services.get(IHandlingUnitsBL.class);
		handlingUnitsDAO = Services.get(IHandlingUnitsDAO.class);
		trxManager = Services.get(ITrxManager.class);
		inventoryService = InventoryService.newInstanceForUnitTesting();
		orgId = AdempiereTestHelper.createOrgWithTimeZone();

		final I_M_Warehouse warehouse = load(defaultLocatorId.getWarehouseId(), I_M_Warehouse.class);
		warehouse.setValue("warehouse");
		warehouse.setName("warehouse");
		save(warehouse);
		helper.addEmptiesNetworkLine(warehouse);

		int seqNo = 1000;
		for (final AttributeCode identifier : IDENTIFIERS)
		{
			HUPIAttributeBuilder.newInstance(new AttributesTestHelper().createM_Attribute(identifier.getCode(), X_M_Attribute.ATTRIBUTEVALUETYPE_StringMax40, true))
					.setM_HU_PI(helper.huDefNone)
					.setTransferStrategyClass(CopyHUAttributeTransferStrategy.class)
					.setSeqNo(seqNo++)
					.create();
		}
	}

	//
	//
	// ------------------------------------------------------------------------------------------------------------
	//
	//

	static Stream<Arguments> countChangesTheNumberOfTUs()
	{
		return Stream.of(
				// one group
				bothLinks("10", "[68x10]", "250", "[25x10]"),
				bothLinks("10", "[8x10]", "550", "[55x10]"),
				bothLinks("15", "[76=1152]", "150", "[10x15]"),
				bothLinks("10", "[25x3]", "90", "[9x10]"),
				bothLinks("10", "[25x3]", "60", "[6x10]"),
				bothLinks("10", "[10x12]", "60", "[6x10]"),
				bothLinks("10", "[8x10]", "75", "[7x10] + 1x5"),
				bothLinks("10", "[8x10]", "7", "1x7"),
				bothLinks("10", "[8=4]", "7", "1x7"),
				// less than one full TU of a group: the group stays
				bothLinks("10", "[8x10]", "7", "[1x7]"),
				bothLinks("10", "[8=4]", "7", "[1x7]"),
				bothLinks("10", "[1x10]", "7", "[1x7]"),
				bothLinks("10", "[1x7]", "5", "[1x5]"),
				bothLinks("10", "[1x7]", "25", "[2x10] + 1x5"),
				bothLinks("10", "[8x10] + 1x5", "7", "[1x7]"),
				bothLinks("10", "[1x3] + 1x4 + 1x5", "11", "[1x10] + 1x1"),
				bothLinks(INFINITE, "[8x10]", "60", "[6x10]"),
				// group and separate TUs
				bothLinks("10", "[25x3] + 1x5", "82", "8x10 + 1x2"),
				bothLinks("10", "[7x10] + 1x5", "72", "7x10 + 1x2"),
				bothLinks("10", "[7x10] + 1x5", "78", "7x10 + 1x8"),
				bothLinks("10", "[7x10] + 1x5", "80", "8x10"),
				bothLinks("10", "[7x10] + 1x5", "250", "25x10"),
				bothLinks("10", "[7x10] + 1x5", "60", "6x10"),
				bothLinks("10", "[7x10] + 1x2", "90", "9x10"),
				bothLinks("10", "[7x10] + 1x2", "80", "8x10"),
				bothLinks("10", "[5x12] + 1x3", "60", "6x10"),
				// two groups
				bothLinks("10", "[20x10] + [5x10]", "180", "18x10"),
				// separate TUs
				bothLinks("10", "8x13", "90", "9x10"),
				bothLinks("10", "25x3", "90", "9x10"),
				bothLinks("10", "8x10", "55", "5x10 + 1x5"),
				bothLinks("10", "8x10", "105", "10x10 + 1x5"),
				bothLinks("10", "8x10", "85", "8x10 + 1x5"),
				// TUs of different kinds are not mixed
				bothLinks("10", "[2x10] lotA + 1x5 lotB + 1x5 lotA", "32", "2x10 lotA + 1x7 lotA + 1x5 lotB"),
				bothLinks("10", "[2x10] lotA + 1x5 lotB", "18", "1x10 lotA + 1x8 lotA"),
				bothLinks("10", "[2x10] lotA + [8=4] lotB", "34", "[3x10] lotA + [1x4] lotB"),
				Stream.of(Link.values()).map(link -> Arguments.of("10", "[4x10] + [5x6] boxB", "80", "[5x10] + [5x6] boxB", link))
		).flatMap(rows -> rows);
	}

	private static Stream<Arguments> bothLinks(final String capacity, final String start, final String qtyCount, final String expected)
	{
		return Stream.of(Link.NONE, Link.PALLET_AND_TUS).map(link -> Arguments.of(capacity, start, qtyCount, expected, link));
	}

	@ParameterizedTest(name = "capacity {0}: {1} counted {2} -> {3}, packing instruction linked: {4}")
	@MethodSource
	void countChangesTheNumberOfTUs(final String capacity, final String start, final String qtyCount, final String expected, final Link link)
	{
		setupPieces(capacity);
		final I_M_HU pallet = createPallet(start, link);

		count(pallet, qtyCount);
		assertPallet(pallet, qtyCount, expected);
	}

	@ParameterizedTest(name = "packing instruction linked: {0}")
	@CsvSource({ "NONE", "PALLET_AND_TUS" })
	void countAndCountBack(final Link link)
	{
		setupPieces("10");
		final I_M_HU pallet = createPallet("[68x10]", link);

		count(pallet, "250");
		assertPallet(pallet, "250", "[25x10]");

		count(pallet, "680");
		assertPallet(pallet, "680", "68x10");
	}

	/**
	 * A group which was counted to less than one full TU is filled first and used up first by the next count
	 */
	@ParameterizedTest(name = "[8x10] counted 7, then {0} -> {1}")
	@CsvSource({
			"25, [2x10] + 1x5",
			"9,  [1x9]",
			"5,  [1x5]",
	})
	void countAgainAfterLessThanOneFullTU(final String secondQtyCount, final String expected)
	{
		setupPieces("10");
		final I_M_HU pallet = createPallet("[8x10]", Link.PALLET_AND_TUS);

		count(pallet, "7");
		assertPallet(pallet, "7", "[1x7]");

		count(pallet, secondQtyCount);
		assertPallet(pallet, secondQtyCount, expected);
	}

	/**
	 * The capacity has a UOM which can't be converted to the product's UOM, so it's handled like a missing capacity
	 */
	@ParameterizedTest(name = "{0} counted {1} -> {2}, packing instruction linked: {3}")
	@CsvSource({
			// start, qtyCount, expected, link
			"[8x10], 60, [6x10], NONE",
			"[8x10], 60, [6x10], PALLET_AND_TUS",
			"[8=84], 60, [8=60], NONE",
			"[8=84], 60, [8=60], PALLET_AND_TUS",
	})
	void capacityInUOMWithoutConversion(final String start, final String qtyCount, final String expected, final Link link)
	{
		setupPieces("10");
		final I_M_HU pallet = createPallet(start, link);
		final I_M_HU_PI_Item_Product capacity = boxA.getCapacity();
		capacity.setC_UOM_ID(BusinessTestHelper.createUOM("Bundles", X_C_UOM.UOMTYPE_Other, 0).getC_UOM_ID());
		save(capacity);

		count(pallet, qtyCount);
		assertPallet(pallet, qtyCount, expected);
	}

	/**
	 * The inventory line has another UOM than the product: 1 "Boxes" = 10 pieces
	 */
	@ParameterizedTest(name = "{0} counted {1} boxes -> {3}, packing instruction linked: {4}")
	@CsvSource({
			// start, qtyCountBoxes, expectedPieces, expected, link
			"[8x10], 5,  50,  [5x10], NONE",
			"[8x10], 5,  50,  [5x10], PALLET_AND_TUS",
			"8x10,   10, 100, 10x10,  NONE",
			"8x10,   10, 100, 10x10,  PALLET_AND_TUS",
	})
	void countInAnotherUOM(final String start, final String qtyCountBoxes, final String expectedPieces, final String expected, final Link link)
	{
		setupPieces("10");
		final I_C_UOM uomBoxes = BusinessTestHelper.createUOM("Boxes", X_C_UOM.UOMTYPE_Other, 0);
		BusinessTestHelper.createUOMConversion(CreateUOMConversionRequest.builder()
				.productId(productId)
				.fromUomId(UomId.ofRepoId(uomBoxes.getC_UOM_ID()))
				.toUomId(UomId.ofRepoId(uom.getC_UOM_ID()))
				.fromToMultiplier(BigDecimal.TEN)
				.build());
		final I_M_HU pallet = createPallet(start, link);

		count(pallet, getQty(pallet).divide(BigDecimal.TEN), qtyCountBoxes, uomBoxes);
		assertPallet(pallet, expectedPieces, expected);
	}

	/**
	 * The only TU item of the pallet's packing instruction is bound to the partner of the pallet.
	 */
	@ParameterizedTest(name = "packing instruction linked: {0}")
	@CsvSource({ "NONE", "PALLET_AND_TUS" })
	void newTUOnAPalletWhoseTUItemIsBoundToThePartner(final Link link)
	{
		final I_C_BPartner partner = newInstance(I_C_BPartner.class);
		partner.setValue("partner");
		partner.setName("partner");
		save(partner);
		final BPartnerId partnerId = BPartnerId.ofRepoId(partner.getC_BPartner_ID());

		setup(createPieceUOM(), "10", partnerId);
		final I_M_HU pallet = createPallet("8x10", link);
		pallet.setC_BPartner_ID(partnerId.getRepoId());
		save(pallet);

		count(pallet, "85");
		assertPallet(pallet, "85", "8x10 + 1x5");
	}

	/**
	 * The item of the pallet's packing instruction is bound to the counted product. If there is also an item without product, the pallet keeps its own one.
	 */
	@ParameterizedTest(name = "{0} counted {1} -> {2}, also an item without product: {3}")
	@CsvSource({
			"[68x10], 250, [25x10],     false",
			"[68x10], 250, [25x10],     true",
			"8x10,    85,  8x10 + 1x5,  false",
			"8x10,    85,  8x10 + 1x5,  true",
	})
	void palletWhoseTUItemIsBoundToTheProduct(final String start, final String qtyCount, final String expected, final boolean isAlsoItemWithoutProduct)
	{
		setupPieces("10");
		final I_M_HU_PI_Item palletItem = boxA.getPalletItem();
		palletItem.setM_Product_ID(productId.getRepoId());
		save(palletItem);
		if (isAlsoItemWithoutProduct)
		{
			helper.createHU_PI_Item_IncludedHU(piPallet, boxA.getPi(), new BigDecimal("200"));
		}
		final I_M_HU pallet = createPallet(start, Link.NONE);

		count(pallet, qtyCount);
		assertPallet(pallet, qtyCount, expected);
		assertThat(getTUs(pallet))
				.as("packing instruction item of the TUs")
				.allSatisfy(tu -> assertThat(tu.getM_HU_Item_Parent().getM_HU_PI_Item_ID()).isEqualTo(palletItem.getM_HU_PI_Item_ID()));
	}

	/**
	 * New TUs get the lot and the best-before date, but not what identifies one single TU. Remaining TUs keep their own identifiers.
	 */
	@ParameterizedTest(name = "{0} counted {1} -> {2}, packing instruction linked: {4}")
	@CsvSource({
			// start, qtyCount, expected, expectedTUsWithIdentifiers, link
			"8x10 lotA,                             105, 10x10 lotA + 1x5 lotA, 8, NONE",
			"8x10 lotA,                             105, 10x10 lotA + 1x5 lotA, 8, PALLET_AND_TUS",
			"8x13 lotA,                             90,  9x10 lotA,             8, NONE",
			"8x13 lotA,                             90,  9x10 lotA,             8, PALLET_AND_TUS",
			"[7x10] lotA + 1x5 lotA + 1x7 lotA,     80,  8x10 lotA,             1, NONE",
			"[7x10] lotA + 1x5 lotA + 1x7 lotA,     80,  8x10 lotA,             1, PALLET_AND_TUS",
	})
	void attributesOfNewAndRemainingTUs(final String start, final String qtyCount, final String expected, final int expectedTUsWithIdentifiers, final Link link)
	{
		setupPieces("10");
		final I_M_HU pallet = createPallet(start, link);

		final Map<Integer, String> startIdentifiers = new HashMap<>();
		for (final I_M_HU tu : getTUs(pallet))
		{
			final IAttributeStorage attributes = getAttributeStorage(tu);
			attributes.setSaveOnChange(true);
			attributes.setValue(AttributeConstants.ATTR_BestBeforeDate, BEST_BEFORE_DATE);
			if (!handlingUnitsBL.isAggregateHU(tu))
			{
				IDENTIFIERS.forEach(identifier -> attributes.setValue(identifier, identifier.getCode() + "-" + tu.getM_HU_ID()));
			}
			attributes.saveChangesIfNeeded();
			startIdentifiers.put(tu.getM_HU_ID(), getIdentifiers(tu));
		}
		assertThat(startIdentifiers.values()).as("identifiers before the count").doesNotHaveDuplicates();

		count(pallet, qtyCount);
		assertPallet(pallet, qtyCount, expected);

		int countTUsWithIdentifiers = 0;
		for (final I_M_HU tu : getTUs(pallet))
		{
			final String identifiers = getIdentifiers(tu);
			assertThat(identifiers).as("identifiers of %s", tu).isEqualTo(startIdentifiers.getOrDefault(tu.getM_HU_ID(), ""));
			if (!identifiers.isEmpty())
			{
				countTUsWithIdentifiers++;
			}

			final IAttributeStorage attributes = getAttributeStorage(tu);
			assertThat(attributes.getValueAsDate(AttributeConstants.ATTR_BestBeforeDate)).as("best-before date of %s", tu).isEqualTo(BEST_BEFORE_DATE);
		}
		assertThat(countTUsWithIdentifiers).as("TUs with their own identifiers").isEqualTo(expectedTUsWithIdentifiers);
	}

	//
	//
	// ------------------------------------------------------------------------------------------------------------
	// QR codes, HU trace, packaging weight, empties
	//
	//

	/**
	 * Less than one full TU is left, so at least one of the labelled TUs is still there and its label has to be found
	 */
	@ParameterizedTest(name = "{0} counted {1}")
	@CsvSource({ "[1x10], 7", "[8x10], 7", "[8x10] + 1x5, 7" })
	void labelOfTheRemainingTUIsFound(final String start, final String qtyCount)
	{
		setupPieces("10");
		final HUQRCodesService huQRCodesService = HUQRCodesService.newInstanceForUnitTesting();
		Services.get(IModelInterceptorRegistry.class).addModelInterceptor(new M_HU(huQRCodesService));
		final I_M_HU pallet = createPallet(start, Link.PALLET_AND_TUS);
		final I_M_HU group = getTUs(pallet).stream().filter(handlingUnitsBL::isAggregateHU).findFirst().orElseThrow(() -> new IllegalStateException("no group"));
		final HuId groupId = HuId.ofRepoId(group.getM_HU_ID());
		final List<HUQRCode> qrCodes = huQRCodesService.getOrCreateQRCodesByHuId(groupId);
		assertThat(qrCodes).isNotEmpty();

		count(pallet, qtyCount);

		assertThat(qrCodes).allSatisfy(qrCode -> assertThat(huQRCodesService.getHuIdByQRCodeIfExists(qrCode)).contains(groupId));
	}

	/**
	 * The product has one QR code for all aggregated TUs, so the TU which was split off gets it too
	 */
	@Test
	void newTUSharesTheQRCodeOfTheGroup()
	{
		setupPieces("10");
		final I_QRCode_Configuration qrCodeConfiguration = newInstance(I_QRCode_Configuration.class);
		qrCodeConfiguration.setName("one QR code for aggregated TUs");
		qrCodeConfiguration.setIsOneQRCodeForAggregatedHUs(true);
		save(qrCodeConfiguration);
		final I_M_Product product = load(productId, I_M_Product.class);
		product.setQRCode_Configuration_ID(qrCodeConfiguration.getQRCode_Configuration_ID());
		save(product);

		final HUQRCodesService huQRCodesService = HUQRCodesService.newInstanceForUnitTesting();
		final I_M_HU pallet = createPallet("[8x10]", Link.PALLET_AND_TUS);
		final HUQRCode groupQRCode = huQRCodesService.getQRCodeByHuId(HuId.ofRepoId(getTUs(pallet).get(0).getM_HU_ID()));

		count(pallet, "75");
		assertPallet(pallet, "75", "[7x10] + 1x5");

		assertThat(huQRCodesService.getFirstQRCodeByHuIdIfExists(HuId.ofRepoId(getSeparateTU(pallet).getM_HU_ID()))).contains(groupQRCode);
	}

	/**
	 * A new TU which was filled from another TU of the pallet is linked to it in the HU trace.
	 * NOTE: an instance writes the trace after the commit, so it's also written after the count here.
	 */
	@ParameterizedTest(name = "{0} counted {1}, new TUs: {2}")
	@CsvSource({
			"[8x10], 75, 1",
			"8x13,   90, 1",
			"[8x10], 7,  0",
			"[1x10], 7,  0",
	})
	void newTUIsLinkedInTheTrace(final String start, final String qtyCount, final int expectedNewTUs)
	{
		setupPieces("10");
		final I_M_HU pallet = createPallet(start, Link.PALLET_AND_TUS);
		final List<Integer> startTUIds = getIds(getTUs(pallet));
		final List<Integer> startTrxIds = POJOLookupMap.get().getRecords(I_M_HU_Trx_Hdr.class).stream()
				.map(I_M_HU_Trx_Hdr::getM_HU_Trx_Hdr_ID)
				.collect(Collectors.toList());

		count(pallet, qtyCount);
		writeTrace(startTrxIds);

		final List<I_M_HU> newTUs = getTUs(pallet).stream().filter(tu -> !startTUIds.contains(tu.getM_HU_ID())).collect(Collectors.toList());
		assertThat(newTUs).as("new TUs").hasSize(expectedNewTUs);

		final List<I_M_HU_Trace> traces = POJOLookupMap.get().getRecords(I_M_HU_Trace.class);
		newTUs.stream()
				.flatMap(tu -> new HUAccessService().retrieveVhus(HuId.ofRepoId(tu.getM_HU_ID())).stream())
				.forEach(vhu -> assertThat(traces).as("trace from the source to the new TU")
						.anyMatch(trace -> trace.getVHU_ID() == vhu.getM_HU_ID() && trace.getVHU_Source_ID() > 0));
	}

	private void writeTrace(final List<Integer> ignoredTrxIds)
	{
		final HUTraceEventsService traceService = new HUTraceEventsService(new HUTraceRepository(), new HUAccessService(), inventoryService);
		final Map<Integer, List<I_M_HU_Trx_Line>> linesByTrxId = POJOLookupMap.get().getRecords(I_M_HU_Trx_Line.class).stream()
				.collect(Collectors.groupingBy(I_M_HU_Trx_Line::getM_HU_Trx_Hdr_ID));
		POJOLookupMap.get().getRecords(I_M_HU_Trx_Hdr.class).stream()
				.filter(trx -> !ignoredTrxIds.contains(trx.getM_HU_Trx_Hdr_ID()))
				.forEach(trx -> traceService.createAndAddFor(trx, linesByTrxId.getOrDefault(trx.getM_HU_Trx_Hdr_ID(), ImmutableList.of())));
	}

	/**
	 * The packaging weight follows the number of TUs, but no empties are moved
	 */
	@ParameterizedTest(name = "{0} counted {1}: {2} TUs -> {3} TUs")
	@CsvSource({
			// start, qtyCount, startTUs, expectedTUs
			"[8x10],                   60,  8,  6",
			"[8x10],                   75,  8,  8",
			"[8x10],                   105, 8,  11",
			"[8x10],                   7,   8,  1",
			"[1x10],                   7,   1,  1",
			"8x10,                     55,  8,  6",
			"8x10,                     105, 8,  11",
			"8x13,                     90,  8,  9",
			"[1x3] + 1x4,              6,   2,  1",
			"1x4 + 1x3,                6,   2,  1",
			"[2x10] lotA + [8=4] lotB, 34,  10, 4",
	})
	void tareFollowsTheNumberOfTUsWithoutEmptiesMovement(final String start, final String qtyCount, final int startTUs, final int expectedTUs)
	{
		final BigDecimal boxWeight = new BigDecimal("2");
		setupPieces("10");
		final I_M_Product box = load(pmIFCO.getM_Product_ID(), I_M_Product.class);
		box.setWeight(boxWeight);
		save(box);
		final I_M_HU pallet = createPallet(start, Link.PALLET_AND_TUS);
		final BigDecimal emptyPalletWeight = load(pmPallets.getM_Product_ID(), I_M_Product.class).getWeight();
		final int startMovementLines = POJOLookupMap.get().getRecords(I_M_MovementLine.class).size();

		count(pallet, qtyCount);

		assertThat(getTUs(pallet).stream().mapToInt(tu -> handlingUnitsBL.getTUsCount(tu).toInt()).sum()).as("number of TUs").isEqualTo(expectedTUs);
		assertThat(getTare(pallet)).as("tare of the pallet, before the count there were %s TUs", startTUs)
				.isEqualByComparingTo(emptyPalletWeight.add(boxWeight.multiply(BigDecimal.valueOf(expectedTUs))));
		assertThat(getTUs(pallet)).allSatisfy(tu -> assertThat(getTare(tu)).as("tare of %s", tu)
				.isEqualByComparingTo(boxWeight.multiply(handlingUnitsBL.getTUsCount(tu).toBigDecimal())));
		assertThat(POJOLookupMap.get().getRecords(I_M_MovementLine.class)).as("empties movement lines").hasSize(startMovementLines);
	}

	private BigDecimal getTare(final I_M_HU hu)
	{
		return getAttributeStorage(hu).getValueAsBigDecimal(Weightables.ATTR_WeightTare);
	}

	/**
	 * The warehouse has no line in the empties network
	 */
	@ParameterizedTest(name = "{0} counted {1}")
	@CsvSource({ "[8x10], 60", "[8x10], 75", "[8x10], 100", "[8x10], 7", "8x10, 60", "8x10, 100" })
	void countWithoutEmptiesNetworkLine(final String start, final String qtyCount)
	{
		setupPieces("10");
		final I_M_HU pallet = createPallet(start, Link.PALLET_AND_TUS);
		POJOLookupMap.get().getRecords(I_DD_NetworkDistributionLine.class).forEach(InterfaceWrapperHelper::delete);
		SpringContextHolder.registerJUnitBean(new DistributionNetworkRepository());

		count(pallet, qtyCount);
		assertThat(getQty(pallet)).as("total of the pallet").isEqualByComparingTo(qtyCount);
	}

	//
	//
	// ------------------------------------------------------------------------------------------------------------
	// Not changed by the rule above
	//
	//

	@ParameterizedTest(name = "capacity {0}: {1} counted {2} -> {3}, packing instruction linked: {4}")
	@CsvSource({
			// nothing to book
			"15,       [76=1152], 1152, [76=1152], NONE",
			"15,       [76=1152], 1152, [76=1152], PALLET_AND_TUS",
			// no number of pieces per TU
			"infinite, [8=84],    60,   [8=60],    NONE",
			"infinite, [8=84],    60,   [8=60],    PALLET_AND_TUS",
			// box A has no number of pieces per TU, so box B is not handled either
			"infinite, [8=84] + [6x6] boxB, 60, [8=42] + [6x3] boxB, NONE",
			"infinite, [8=84] + [6x6] boxB, 60, [8=42] + [6x3] boxB, PALLET_AND_TUS",
	})
	void numberOfTUsIsKept(final String capacity, final String start, final String qtyCount, final String expected, final Link link)
	{
		setupPieces(capacity);
		final I_M_HU pallet = createPallet(start, link);

		count(pallet, qtyCount);
		assertPallet(pallet, qtyCount, expected);
	}

	/**
	 * A group with one TU tells nothing about the pieces per TU, so without a stored capacity it's kept as one TU
	 */
	@Test
	void groupWithOneTUAndInfiniteCapacity()
	{
		setupPieces(INFINITE);
		final I_M_HU pallet = createPallet("[6x10]", Link.NONE);

		count(pallet, "7");
		assertPallet(pallet, "7", "[1x7]");

		count(pallet, "25");
		assertPallet(pallet, "25", "[1x25]");
	}

	@Test
	void countZeroDestroysThePallet()
	{
		setupPieces("10");
		final I_M_HU pallet = createPallet("[68x10]", Link.NONE);

		count(pallet, "0");
		assertThat(getQty(pallet)).isZero();
		assertThat(load(pallet.getM_HU_ID(), I_M_HU.class).getHUStatus()).isEqualTo(X_M_HU.HUSTATUS_Destroyed);
	}

	/**
	 * The TU itself is counted, not its pallet
	 */
	@Test
	void singleTU()
	{
		setupPieces("10");
		final I_M_HU pallet = createPallet("[7x10] + 1x10", Link.NONE);
		final I_M_HU tu = getSeparateTU(pallet);

		count(tu, "7");
		assertThat(getQty(tu)).isEqualByComparingTo("7");
		assertPallet(pallet, "77", "[7x10] + 1x7");
	}

	@Test
	void loosePieces()
	{
		setupPieces("10");
		final HUProducerDestination producer = HUProducerDestination.ofVirtualPI();
		producer.setLocatorId(defaultLocatorId);
		producer.setHUStatus(X_M_HU.HUSTATUS_Active);
		loadInto(producer, productId, uom, new BigDecimal("100"));
		final I_M_HU hu = producer.getSingleCreatedHU().orElseThrow(() -> new IllegalStateException("no HU"));

		count(hu, "80");
		assertThat(getQty(hu)).isEqualByComparingTo("80");
		assertThat(load(hu.getM_HU_ID(), I_M_HU.class).getHUStatus()).isEqualTo(X_M_HU.HUSTATUS_Active);
	}

	@Test
	void loosePiecesOnAPalletWithTUs()
	{
		setupPieces("10");
		final I_M_HU_PI_Item palletItemForLoosePieces = helper.createHU_PI_Item_IncludedHU(piPallet, helper.huDefVirtual, BigDecimal.ONE);
		final I_M_HU pallet = createPallet("[7x10]", Link.NONE);
		final I_M_HU group = getTUs(pallet).get(0);

		final HUProducerDestination producer = HUProducerDestination.ofVirtualPI()
				.setParent_HU_Item(handlingUnitsDAO.createHUItemIfNotExists(pallet, palletItemForLoosePieces).getLeft());
		producer.setLocatorId(defaultLocatorId);
		producer.setHUStatus(X_M_HU.HUSTATUS_Active);
		loadInto(producer, productId, uom, BigDecimal.TEN);
		final I_M_HU loosePieces = producer.getSingleCreatedHU().orElseThrow(() -> new IllegalStateException("no HU"));
		assertThat(getQty(pallet)).as("pallet before the count").isEqualByComparingTo("80");

		count(pallet, "40");
		assertThat(getQty(pallet)).as("total of the pallet").isEqualByComparingTo("40");
		assertThat(getIds(getTUs(pallet))).containsExactlyInAnyOrder(group.getM_HU_ID(), loosePieces.getM_HU_ID());
		assertThat(handlingUnitsBL.getTUsCount(load(group.getM_HU_ID(), I_M_HU.class)).toInt()).as("TUs of the group").isEqualTo(7);
		assertThat(getQty(group)).as("group").isEqualByComparingTo("35");
		assertThat(getQty(loosePieces)).as("loose pieces").isEqualByComparingTo("5");
	}

	@Test
	void productStockedInKg()
	{
		setup(uomKg, "10", null);
		final I_M_HU pallet = createPallet("[40x10]", Link.NONE);

		count(pallet, "410");
		assertPallet(pallet, "410", "[40=410]");
	}

	@Test
	void tuWithSecondProduct()
	{
		setupPieces("10");
		final I_M_HU pallet = createPallet("[7x10] + 1x10", Link.NONE);

		final I_M_HU tu = getSeparateTU(pallet);
		final ProductId secondProductId = BusinessTestHelper.createProductId("second product", uom);
		final I_M_HU_Item tuMaterialItem = handlingUnitsDAO.retrieveItems(tu).stream()
				.filter(item -> X_M_HU_Item.ITEMTYPE_Material.equals(item.getItemType()))
				.findFirst()
				.orElseThrow(() -> new IllegalStateException("no material item"));
		final HUProducerDestination producer = HUProducerDestination.ofVirtualPI().setParent_HU_Item(tuMaterialItem);
		producer.setLocatorId(defaultLocatorId);
		producer.setHUStatus(X_M_HU.HUSTATUS_Active);
		loadInto(producer, secondProductId, uom, new BigDecimal("4"));
		assertThat(getQty(tu, secondProductId)).isEqualByComparingTo("4");

		count(pallet, "40");
		assertPallet(pallet, "40", "[7=35] + 1x5");
		assertThat(getQty(tu, secondProductId)).as("second product").isEqualByComparingTo("4");
	}

	//
	//
	// ------------------------------------------------------------------------------------------------------------
	// Master data
	//
	//

	private void setupPieces(final String capacity)
	{
		setup(createPieceUOM(), capacity, null);
	}

	/**
	 * NOTE: {@code uomEach} of the test helper has the type "weight", and products stocked in a weight UOM are not handled by the rule tested here.
	 */
	private static I_C_UOM createPieceUOM()
	{
		return BusinessTestHelper.createUOM("Pieces", X_C_UOM.UOMTYPE_Other, 0);
	}

	private void setup(@NonNull final I_C_UOM uom, @NonNull final String capacity, @Nullable final BPartnerId palletItemPartnerId)
	{
		this.uom = uom;

		final I_M_Product product = BusinessTestHelper.createProduct("product", uom);
		productWeight = uom.getC_UOM_ID() == uomKg.getC_UOM_ID() ? BigDecimal.ONE : WEIGHT_PER_PIECE;
		product.setWeight(productWeight);
		save(product);
		productId = ProductId.ofRepoId(product.getM_Product_ID());

		piPallet = helper.createHUDefinition("Pallet", X_M_HU_PI_Version.HU_UNITTYPE_LoadLogistiqueUnit);
		helper.createHU_PI_Item_PackingMaterial(piPallet, pmPallets);
		boxA = createBox("Box A", capacity, palletItemPartnerId);
		boxB = createBox("Box B", "6", palletItemPartnerId);
	}

	private Box createBox(final String name, final String capacity, @Nullable final BPartnerId palletItemPartnerId)
	{
		final I_M_HU_PI pi = helper.createHUDefinition(name, X_M_HU_PI_Version.HU_UNITTYPE_TransportUnit);
		helper.createHU_PI_Item_PackingMaterial(pi, pmIFCO);

		final boolean infinite = INFINITE.equals(capacity);
		final I_M_HU_PI_Item_Product itemProduct = helper.assignProduct(
				helper.createHU_PI_Item_Material(pi),
				productId,
				infinite ? BigDecimal.ZERO : new BigDecimal(capacity),
				uom);
		itemProduct.setIsInfiniteCapacity(infinite);
		save(itemProduct);

		return new Box(pi, helper.createHU_PI_Item_IncludedHU(piPallet, pi, new BigDecimal("200"), palletItemPartnerId), itemProduct);
	}

	//
	//
	// ------------------------------------------------------------------------------------------------------------
	// Create and count HUs
	//
	//

	/**
	 * Creates the pallet without using an inventory, so the result does not depend on the tested code.
	 */
	private I_M_HU createPallet(final String description, final Link link)
	{
		I_M_HU pallet = null;
		for (final TUs tus : TUs.parse(description))
		{
			final int countSteps = tus.isGroup() ? 1 : tus.getCount();
			for (int i = 0; i < countSteps; i++)
			{
				pallet = addTUs(pallet, tus);
			}
		}
		Check.assumeNotNull(pallet, "pallet is not null");

		pallet.setM_HU_PI_Item_Product_ID(link == Link.NONE ? -1 : boxA.getCapacity().getM_HU_PI_Item_Product_ID());
		save(pallet);
		for (final I_M_HU tu : getTUs(pallet))
		{
			tu.setM_HU_PI_Item_Product_ID(link == Link.PALLET_AND_TUS ? getBox(tu).getCapacity().getM_HU_PI_Item_Product_ID() : -1);
			save(tu);
		}

		assertThat(TUs.format(getContent(pallet), true)).as("pallet before the count").isEqualTo(TUs.format(TUs.parse(description), true));
		getTUs(pallet).forEach(this::assertWeightNet);
		return pallet;
	}

	/**
	 * Adds one group or one separate TU
	 */
	private I_M_HU addTUs(@Nullable final I_M_HU existingPallet, final TUs tus)
	{
		final Box box = TAG_BoxB.equals(tus.getTag()) ? boxB : boxA;
		final BigDecimal qtyToLoad = tus.isGroup() ? tus.getQtyTotal() : tus.getQtyPerTU();

		final BigDecimal qtyPerLoadedTU;
		if (!tus.isGroup())
		{
			qtyPerLoadedTU = qtyToLoad.add(BigDecimal.ONE); // a TU which is not full becomes a separate one
		}
		else if (tus.isEven())
		{
			qtyPerLoadedTU = tus.getQtyPerTU();
		}
		else
		{
			qtyPerLoadedTU = qtyToLoad; // the number of TUs is set below
		}

		final LUTUProducerDestination producer = new LUTUProducerDestination();
		producer.setLocatorId(defaultLocatorId);
		producer.setHUStatus(X_M_HU.HUSTATUS_Active);
		if (existingPallet != null)
		{
			producer.setLU(existingPallet);
		}
		else
		{
			producer.setLUPI(piPallet);
			producer.setMaxLUs(1);
		}
		producer.setLUItemPI(box.getPalletItem());
		producer.setTUPI(box.getPi());
		producer.setMaxTUsPerLUInfinite();
		producer.addCUPerTU(productId, qtyPerLoadedTU, uom);

		final List<Integer> existingTUIds = existingPallet != null ? getIds(getTUs(existingPallet)) : ImmutableList.of();
		loadInto(producer, productId, uom, qtyToLoad);

		final I_M_HU pallet = existingPallet != null ? existingPallet : producer.getSingleCreatedHU().orElseThrow(() -> new IllegalStateException("no pallet"));

		final List<I_M_HU> newTUs = getTUs(pallet).stream().filter(tu -> !existingTUIds.contains(tu.getM_HU_ID())).collect(Collectors.toList());
		assertThat(newTUs).as("new group or TU for %s", tus).hasSize(1);
		final I_M_HU newTU = newTUs.get(0);
		assertThat(handlingUnitsBL.isAggregateHU(newTU)).as("is group").isEqualTo(tus.isGroup());

		if (tus.isGroup() && !tus.isEven())
		{
			final I_M_HU_Item groupItem = newTU.getM_HU_Item_Parent();
			groupItem.setQty(BigDecimal.valueOf(tus.getCount()));
			save(groupItem);
		}
		if (tus.isLot())
		{
			final IAttributeStorage attributes = getAttributeStorage(newTU);
			attributes.setSaveOnChange(true);
			attributes.setValue(AttributeConstants.ATTR_LotNumber, tus.getTag());
			attributes.saveChangesIfNeeded();
		}
		return pallet;
	}

	private void loadInto(final IHUProducerAllocationDestination producer, final ProductId productId, final I_C_UOM uom, final BigDecimal qty)
	{
		HULoader.of(helper.createDummySourceDestination(productId, Quantity.QTY_INFINITE, uom, true), producer)
				.setAllowPartialUnloads(false)
				.setAllowPartialLoads(false)
				.load(AllocationUtils.builder()
						.setHUContext(helper.createMutableHUContextOutOfTransaction())
						.setProduct(productId)
						.setQuantity(Quantity.of(qty, uom))
						.setDateAsToday()
						.setFromReferencedModel(null)
						.setForceQtyAllocation(false)
						.setDeleteEmptyAndJustCreatedAggregatedTUs(true)
						.create());
	}

	private void count(final I_M_HU hu, final String qtyCount)
	{
		count(hu, getQty(hu), qtyCount, uom);
	}

	private void count(final I_M_HU hu, final BigDecimal qtyBook, final String qtyCount, final I_C_UOM lineUOM)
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
		line.setM_Product_ID(productId.getRepoId());
		line.setC_UOM_ID(lineUOM.getC_UOM_ID());
		line.setM_Locator_ID(defaultLocatorId.getRepoId());
		line.setHUAggregationType(HUAggregationType.SINGLE_HU.getCode());
		line.setM_HU_ID(hu.getM_HU_ID());
		line.setQtyBook(qtyBook);
		line.setQtyCount(new BigDecimal(qtyCount));
		line.setIsCounted(true);
		save(line);

		trxManager.runInThreadInheritedTrx(() -> inventoryService.syncToHUs(inventory));
	}

	//
	//
	// ------------------------------------------------------------------------------------------------------------
	// Read and compare HUs
	//
	//

	private void assertPallet(final I_M_HU pallet, final String expectedQty, final String expected)
	{
		assertThat(getQty(pallet)).as("total of the pallet").isEqualByComparingTo(expectedQty);

		final List<TUs> expectedContent = TUs.parse(expected);
		final boolean keepGroups = expectedContent.stream().anyMatch(TUs::isGroup);
		assertThat(TUs.format(getContent(pallet), keepGroups)).as("TUs on the pallet").isEqualTo(TUs.format(expectedContent, keepGroups));

		assertThat(getTUs(pallet)).as("status of the TUs").allMatch(tu -> X_M_HU.HUSTATUS_Active.equals(tu.getHUStatus()));
		getTUs(pallet).forEach(this::assertWeightNet);
	}

	private void assertWeightNet(final I_M_HU tu)
	{
		assertThat(getAttributeStorage(tu).getValueAsBigDecimal(Weightables.ATTR_WeightNet)).as("net weight of %s", tu)
				.isEqualByComparingTo(getQty(tu).multiply(productWeight));
	}

	private List<TUs> getContent(final I_M_HU pallet)
	{
		return getTUs(pallet).stream()
				.map(tu -> {
					final boolean group = handlingUnitsBL.isAggregateHU(tu);
					final int count = group ? tu.getM_HU_Item_Parent().getQty().intValueExact() : 1;
					return new TUs(group, count, getQty(tu), getTag(tu));
				})
				.collect(Collectors.toList());
	}

	/**
	 * @return groups and separate TUs, also empty or destroyed ones if they are still on the pallet
	 */
	private List<I_M_HU> getTUs(final I_M_HU pallet)
	{
		final List<I_M_HU> result = new ArrayList<>();
		for (final I_M_HU_Item item : handlingUnitsDAO.retrieveItems(load(pallet.getM_HU_ID(), I_M_HU.class)))
		{
			result.addAll(handlingUnitsDAO.retrieveIncludedHUs(item));
		}
		return result;
	}

	private I_M_HU getSeparateTU(final I_M_HU pallet)
	{
		final List<I_M_HU> separateTUs = getTUs(pallet).stream().filter(tu -> !handlingUnitsBL.isAggregateHU(tu)).collect(Collectors.toList());
		assertThat(separateTUs).hasSize(1);
		return separateTUs.get(0);
	}

	private static List<Integer> getIds(final List<I_M_HU> hus)
	{
		return hus.stream().map(I_M_HU::getM_HU_ID).collect(Collectors.toList());
	}

	private Box getBox(final I_M_HU tu)
	{
		final I_M_HU_PI pi = handlingUnitsBL.getEffectivePI(tu);
		return Stream.of(boxA, boxB)
				.filter(box -> box.getPi().getM_HU_PI_ID() == pi.getM_HU_PI_ID())
				.findFirst()
				.orElseThrow(() -> new AssertionError("Neither box A nor box B, but '" + pi.getName() + "' is on the pallet: " + tu));
	}

	private String getTag(final I_M_HU tu)
	{
		final String lot = getAttributeStorage(tu).getValueAsString(AttributeConstants.ATTR_LotNumber);
		return Stream.of(getBox(tu) == boxB ? TAG_BoxB : "", lot != null ? lot : "")
				.filter(tag -> !tag.isEmpty())
				.collect(Collectors.joining(" "));
	}

	private String getIdentifiers(final I_M_HU tu)
	{
		final IAttributeStorage attributes = getAttributeStorage(tu);
		return IDENTIFIERS.stream()
				.map(attributes::getValueAsString)
				.filter(Check::isNotBlank)
				.collect(Collectors.joining(", "));
	}

	private BigDecimal getQty(final I_M_HU hu)
	{
		return getQty(hu, productId);
	}

	private BigDecimal getQty(final I_M_HU hu, final ProductId productId)
	{
		final IMutableHUContext huContext = helper.createMutableHUContextOutOfTransaction();
		return huContext.getHUStorageFactory()
				.getStorage(load(hu.getM_HU_ID(), I_M_HU.class))
				.getQty(productId, uom);
	}

	private IAttributeStorage getAttributeStorage(final I_M_HU hu)
	{
		return helper.createMutableHUContextOutOfTransaction()
				.getHUAttributeStorageFactory()
				.getAttributeStorage(load(hu.getM_HU_ID(), I_M_HU.class));
	}

	/**
	 * A group of TUs, or one or more separate TUs with the same content
	 */
	@Value
	private static class TUs
	{
		private static final Pattern PATTERN = Pattern.compile("(\\[)?(\\d+)([x=])(\\d+)]?(?: (\\w+))?");

		boolean group;
		int count;
		BigDecimal qtyTotal;
		String tag;

		static List<TUs> parse(final String description)
		{
			return Stream.of(description.split(" \\+ "))
					.map(TUs::parseOne)
					.collect(Collectors.toList());
		}

		private static TUs parseOne(final String part)
		{
			final Matcher matcher = PATTERN.matcher(part.trim());
			assertThat(matcher.matches()).as("valid description: %s", part).isTrue();

			final int count = Integer.parseInt(matcher.group(2));
			final BigDecimal qty = new BigDecimal(matcher.group(4));
			return new TUs(
					matcher.group(1) != null,
					count,
					"x".equals(matcher.group(3)) ? qty.multiply(BigDecimal.valueOf(count)) : qty,
					matcher.group(5) != null ? matcher.group(5) : "");
		}

		/**
		 * @param keepGroups if false, then a group is written like the same number of separate TUs, unless it is empty or uneven
		 */
		static String format(final List<TUs> list, final boolean keepGroups)
		{
			final List<String> groups = new ArrayList<>();
			final Map<String, Integer> countBySeparateTU = new TreeMap<>(Comparator.reverseOrder());
			for (final TUs tus : list)
			{
				final String suffix = tus.tag.isEmpty() ? "" : " " + tus.tag;
				if (!tus.isEven())
				{
					groups.add("[" + tus.count + "=" + formatQty(tus.qtyTotal) + "]" + suffix);
				}
				else if (tus.group && keepGroups)
				{
					groups.add("[" + tus.count + "x" + formatQty(tus.getQtyPerTU()) + "]" + suffix);
				}
				else
				{
					countBySeparateTU.merge(formatQty(tus.getQtyPerTU()) + suffix, tus.count, Integer::sum);
				}
			}

			return Stream.concat(
							groups.stream().sorted(),
							countBySeparateTU.entrySet().stream().map(entry -> entry.getValue() + "x" + entry.getKey()))
					.collect(Collectors.joining(" + "));
		}

		boolean isEven()
		{
			return !group
					|| (count > 0 && qtyTotal.signum() > 0 && qtyTotal.remainder(BigDecimal.valueOf(count)).signum() == 0);
		}

		BigDecimal getQtyPerTU()
		{
			return qtyTotal.divide(BigDecimal.valueOf(count));
		}

		boolean isLot()
		{
			return tag.startsWith("lot");
		}

		private static String formatQty(final BigDecimal qty)
		{
			return qty.signum() == 0 ? "0" : qty.stripTrailingZeros().toPlainString();
		}
	}
}
