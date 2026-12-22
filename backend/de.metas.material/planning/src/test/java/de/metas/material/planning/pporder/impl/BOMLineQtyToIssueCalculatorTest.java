package de.metas.material.planning.pporder.impl;

import com.google.common.collect.ImmutableList;
import de.metas.business.BusinessTestHelper;
import de.metas.material.planning.pporder.BOMLineQtyToIssue;
import de.metas.material.planning.pporder.OrderBOMLineQuantities;
import de.metas.product.IssuingToleranceSpec;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.CreateUOMConversionRequest;
import de.metas.uom.IUOMConversionBL;
import de.metas.uom.UomId;
import de.metas.util.Services;
import de.metas.util.lang.Percent;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.test.AdempiereTestWatcher;
import org.compiere.model.I_C_UOM;
import org.eevolution.api.BOMComponentType;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(AdempiereTestWatcher.class)
class BOMLineQtyToIssueCalculatorTest
{
	private I_C_UOM uomKg;
	private I_C_UOM uomStk;

	private final List<I_PP_Order_BOMLine> lines = new ArrayList<>();
	private final Map<Integer, OrderBOMLineQuantities> quantitiesByLineId = new HashMap<>();
	private BOMLineQtyToIssueCalculator calculator;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		uomKg = BusinessTestHelper.createUOM("Kg", 3);
		uomStk = BusinessTestHelper.createUOM("Stk", 0);
		lines.clear();
		quantitiesByLineId.clear();
		calculator = new BOMLineQtyToIssueCalculator(
				Services.get(IUOMConversionBL.class),
				line -> quantitiesByLineId.get(line.getPP_Order_BOMLine_ID()));
	}

	@Nested
	class variantWithoutQty
	{
		@Test
		void takesOverWhatTheMainLineStillNeeds()
		{
			line(BOMComponentType.Component, "01", "19.2", "6", uomKg);
			final I_PP_Order_BOMLine variant = line(BOMComponentType.Variant, "01", "0", "0", uomKg);

			assertQtyToIssue(variant, "13.2", uomKg);
		}

		/** The line's own issues are not subtracted: the caller does that, as for every other line. */
		@Test
		void ownIssuesNotSubtracted_otherVariantsAre()
		{
			line(BOMComponentType.Component, "01", "19.2", "6", uomKg);
			line(BOMComponentType.Variant, "01", "0", "3", uomKg);
			final I_PP_Order_BOMLine variant = line(BOMComponentType.Variant, "01", "0", "5", uomKg);

			assertQtyToIssue(variant, "10.2", uomKg);
		}

		@Test
		void ofPackingLine()
		{
			line(BOMComponentType.Component, "01", "19.2", "0", uomKg);
			line(BOMComponentType.Packing, "02", "4", "1", uomStk);
			final I_PP_Order_BOMLine variant = line(BOMComponentType.Variant, "02", "0", "0", uomStk);

			assertQtyToIssue(variant, "3", uomStk);
		}

		/** The quantity of a variant is an alternative to the main line's quantity, so it does not raise the demand of the group. */
		@Test
		void siblingVariantWithQty_doesNotRaiseTheDemand()
		{
			line(BOMComponentType.Component, "01", "10", "0", uomKg);
			line(BOMComponentType.Variant, "01", "7", "2", uomKg);
			final I_PP_Order_BOMLine variant = line(BOMComponentType.Variant, "01", "0", "0", uomKg);

			assertQtyToIssue(variant, "8", uomKg);
		}

		@Test
		void groupOverIssued_isZero()
		{
			line(BOMComponentType.Component, "01", "10", "12", uomKg);
			final I_PP_Order_BOMLine variant = line(BOMComponentType.Variant, "01", "0", "0", uomKg);

			assertQtyToIssue(variant, "0", uomKg);
		}

		/** 2 Stk of the main product, 6 kg each, are 12 kg to be replaced. */
		@Test
		void mainLineInAnotherUOM_convertedWithTheMainProduct()
		{
			final I_PP_Order_BOMLine main = line(BOMComponentType.Component, "01", "3", "1", uomStk);
			conversionStkToKg(main, "6");
			final I_PP_Order_BOMLine variant = line(BOMComponentType.Variant, "01", "0", "0", uomKg);

			assertQtyToIssue(variant, "12", uomKg);
		}

		@Test
		void mainLineNotConvertible_ownQty()
		{
			line(BOMComponentType.Component, "01", "3", "1", uomStk);
			final I_PP_Order_BOMLine variant = line(BOMComponentType.Variant, "01", "0", "0", uomKg);

			assertQtyToIssue(variant, "0", uomKg);
		}

		@Test
		void noMainLineOfItsGroup_ownQty()
		{
			line(BOMComponentType.Component, "01", "10", "0", uomKg);
			line(BOMComponentType.Component, null, "10", "0", uomKg);

			assertQtyToIssue(line(BOMComponentType.Variant, "02", "0", "0", uomKg), "0", uomKg);
			assertQtyToIssue(line(BOMComponentType.Variant, null, "0", "0", uomKg), "0", uomKg);
		}

		/** The booking of the issue checks the tolerance against the line's own quantity: 0 kg + 5 % = 0 kg. */
		@Test
		void percentTolerance_nothingMayBeIssued()
		{
			line(BOMComponentType.Component, "01", "10", "0", uomKg);
			final I_PP_Order_BOMLine variant = line(BOMComponentType.Variant, "01", "0", "0", uomKg, IssuingToleranceSpec.ofPercent(Percent.of(5)));

			assertQtyToIssue(variant, "0", uomKg);
			assertThat(getQtyToIssue(variant).getToleranceSpec()).isNull();
			assertThat(getQtyToIssue(variant).isNotAllowedByTolerance()).isTrue();
		}

		/** 0 kg + 0.5 kg */
		@Test
		void qtyTolerance_cappedAtTheTolerance()
		{
			line(BOMComponentType.Component, "01", "10", "0", uomKg);
			final I_PP_Order_BOMLine variant = line(BOMComponentType.Variant, "01", "0", "0", uomKg, IssuingToleranceSpec.ofQuantity(Quantity.of("0.5", uomKg)));

			assertQtyToIssue(variant, "0.5", uomKg);
			assertThat(getQtyToIssue(variant).getToleranceSpec()).isNull();
			assertThat(getQtyToIssue(variant).isNotAllowedByTolerance()).isFalse();
		}
	}

	@Test
	void variantWithQty_ownQty()
	{
		line(BOMComponentType.Component, "01", "10", "0", uomKg);
		final I_PP_Order_BOMLine variant = line(BOMComponentType.Variant, "01", "7", "0", uomKg);

		assertQtyToIssue(variant, "7", uomKg);
	}

	@Nested
	class mainLine
	{
		@Test
		void nothingIssuedOnVariants_ownQty()
		{
			final I_PP_Order_BOMLine main = line(BOMComponentType.Component, "01", "19.2", "6", uomKg);
			line(BOMComponentType.Variant, "01", "0", "0", uomKg);

			assertQtyToIssue(main, "19.2", uomKg);
		}

		@Test
		void issuedOnVariantWithoutQty_isReplaced()
		{
			final I_PP_Order_BOMLine main = line(BOMComponentType.Component, "01", "19.2", "0", uomKg);
			line(BOMComponentType.Variant, "01", "0", "12", uomKg);
			line(BOMComponentType.Variant, "01", "0", "6", uomKg);

			assertQtyToIssue(main, "1.2", uomKg);
		}

		/** 6 kg issued on the main line and 18 kg on the variant are more than the 19.2 kg: nothing is left, but the 6 kg stay. */
		@Test
		void groupOverIssued_ownIssuesRemain()
		{
			final I_PP_Order_BOMLine main = line(BOMComponentType.Component, "01", "19.2", "6", uomKg);
			line(BOMComponentType.Variant, "01", "0", "18", uomKg);

			assertQtyToIssue(main, "6", uomKg);
		}

		/** A variant with its own quantity is planned in addition, as before. */
		@Test
		void issuedOnVariantWithQty_notReplaced()
		{
			final I_PP_Order_BOMLine main = line(BOMComponentType.Component, "01", "10", "0", uomKg);
			line(BOMComponentType.Variant, "01", "7", "7", uomKg);

			assertQtyToIssue(main, "10", uomKg);
		}

		@Test
		void issuedOnVariantOfAnotherGroup_notReplaced()
		{
			final I_PP_Order_BOMLine main = line(BOMComponentType.Component, "01", "10", "0", uomKg);
			final I_PP_Order_BOMLine withoutGroup = line(BOMComponentType.Component, null, "10", "0", uomKg);
			line(BOMComponentType.Variant, "02", "0", "7", uomKg);

			assertQtyToIssue(main, "10", uomKg);
			assertQtyToIssue(withoutGroup, "10", uomKg);
		}

		/** 6 kg + 4 kg are open; the 8 kg of the variant replace the first line completely and 2 kg of the second one. */
		@Test
		void severalMainLines_filledUpOneAfterTheOther()
		{
			final I_PP_Order_BOMLine main1 = line(BOMComponentType.Component, "01", "10", "4", uomKg);
			final I_PP_Order_BOMLine main2 = line(BOMComponentType.Component, "01", "4", "0", uomKg);
			line(BOMComponentType.Variant, "01", "0", "8", uomKg);

			assertQtyToIssue(main1, "4", uomKg);
			assertQtyToIssue(main2, "2", uomKg);
		}

		/** 12 kg of the variant, 6 kg per Stk, replace 2 Stk. */
		@Test
		void variantInAnotherUOM_convertedWithTheVariantProduct()
		{
			final I_PP_Order_BOMLine main = line(BOMComponentType.Component, "01", "3", "0", uomStk);
			conversionStkToKg(line(BOMComponentType.Variant, "01", "0", "12", uomKg), "6");

			assertQtyToIssue(main, "1", uomStk);
		}

		@Test
		void variantNotConvertible_ownQty()
		{
			final I_PP_Order_BOMLine main = line(BOMComponentType.Component, "01", "3", "0", uomStk);
			line(BOMComponentType.Variant, "01", "0", "12", uomKg);

			assertQtyToIssue(main, "3", uomStk);
		}

		@Test
		void withoutQty_ownQty()
		{
			final I_PP_Order_BOMLine withoutQty = line(BOMComponentType.Component, "01", "0", "0", uomKg);
			line(BOMComponentType.Variant, "01", "0", "3", uomKg);

			assertQtyToIssue(withoutQty, "0", uomKg);
		}

		@Test
		void toleranceIsKept()
		{
			final IssuingToleranceSpec toleranceSpec = IssuingToleranceSpec.ofPercent(Percent.of(5));
			final I_PP_Order_BOMLine main = line(BOMComponentType.Component, "01", "10", "0", uomKg, toleranceSpec);

			assertThat(getQtyToIssue(main).getToleranceSpec()).isEqualTo(toleranceSpec);
		}
	}

	@Nested
	class nothingLeftInVariantGroup
	{
		@Test
		void somethingLeft()
		{
			final I_PP_Order_BOMLine main = line(BOMComponentType.Component, "01", "19.2", "6", uomKg);
			final I_PP_Order_BOMLine variant = line(BOMComponentType.Variant, "01", "0", "12", uomKg);

			assertNothingLeft(main, false);
			assertNothingLeft(variant, false);
		}

		@Test
		void allIssuedOnTheMainLine()
		{
			line(BOMComponentType.Component, "01", "10", "10", uomKg);
			assertNothingLeft(line(BOMComponentType.Variant, "01", "0", "0", uomKg), true);
		}

		@Test
		void allIssuedOnTheVariant()
		{
			final I_PP_Order_BOMLine main = line(BOMComponentType.Component, "01", "10", "0", uomKg);
			final I_PP_Order_BOMLine variant = line(BOMComponentType.Variant, "01", "0", "10", uomKg);

			assertNothingLeft(main, true);
			assertNothingLeft(variant, true);
		}

		/** The tolerance does not allow an issue on the variant, but the main line still needs its quantity. */
		@Test
		void onlyTheToleranceForbidsMore()
		{
			line(BOMComponentType.Component, "01", "10", "0", uomKg);
			assertNothingLeft(line(BOMComponentType.Variant, "01", "0", "0", uomKg, IssuingToleranceSpec.ofPercent(Percent.of(5))), false);
		}

		/** Without an issue on a variant the main line behaves like a line without variant group. */
		@Test
		void mainLineCompleteWithoutVariantIssues()
		{
			final I_PP_Order_BOMLine main = line(BOMComponentType.Component, "01", "10", "10", uomKg);
			line(BOMComponentType.Variant, "01", "0", "0", uomKg);

			assertNothingLeft(main, false);
		}

		private void assertNothingLeft(final I_PP_Order_BOMLine line, final boolean expected)
		{
			assertThat(getQtyToIssue(line).isNothingLeftInVariantGroup()).isEqualTo(expected);
		}
	}

	private BOMLineQtyToIssue getQtyToIssue(final I_PP_Order_BOMLine line)
	{
		return calculator.getQtyToIssue(line, ImmutableList.copyOf(lines));
	}

	private void assertQtyToIssue(final I_PP_Order_BOMLine line, final String expected, final I_C_UOM expectedUOM)
	{
		final Quantity qty = getQtyToIssue(line).getQty();
		assertThat(qty.toBigDecimal()).isEqualByComparingTo(expected);
		assertThat(qty.getUomId().getRepoId()).isEqualTo(expectedUOM.getC_UOM_ID());
	}

	private I_PP_Order_BOMLine line(
			final BOMComponentType componentType,
			@Nullable final String variantGroup,
			final String qtyRequired,
			final String qtyIssued,
			final I_C_UOM uom)
	{
		return line(componentType, variantGroup, qtyRequired, qtyIssued, uom, null);
	}

	private I_PP_Order_BOMLine line(
			final BOMComponentType componentType,
			@Nullable final String variantGroup,
			final String qtyRequired,
			final String qtyIssued,
			final I_C_UOM uom,
			@Nullable final IssuingToleranceSpec toleranceSpec)
	{
		final I_PP_Order_BOMLine line = InterfaceWrapperHelper.newInstance(I_PP_Order_BOMLine.class);
		line.setComponentType(componentType.getCode());
		line.setVariantGroup(variantGroup);
		line.setM_Product_ID(BusinessTestHelper.createProductId("product" + lines.size(), uom).getRepoId());
		line.setC_UOM_ID(uom.getC_UOM_ID());
		InterfaceWrapperHelper.saveRecord(line);

		lines.add(line);
		quantitiesByLineId.put(line.getPP_Order_BOMLine_ID(), OrderBOMLineQuantities.builder()
				.qtyRequired(Quantity.of(qtyRequired, uom))
				.qtyIssuedOrReceived(Quantity.of(qtyIssued, uom))
				.issuingToleranceSpec(toleranceSpec)
				.build());
		return line;
	}

	private void conversionStkToKg(final I_PP_Order_BOMLine line, final String kgPerStk)
	{
		BusinessTestHelper.createUOMConversion(CreateUOMConversionRequest.builder()
				.productId(ProductId.ofRepoId(line.getM_Product_ID()))
				.fromUomId(UomId.ofRepoId(uomStk.getC_UOM_ID()))
				.toUomId(UomId.ofRepoId(uomKg.getC_UOM_ID()))
				.fromToMultiplier(new BigDecimal(kgPerStk))
				.build());
	}
}
