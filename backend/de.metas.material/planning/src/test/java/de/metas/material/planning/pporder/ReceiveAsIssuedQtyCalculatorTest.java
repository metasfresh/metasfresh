package de.metas.material.planning.pporder;

import de.metas.business.BusinessTestHelper;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.quantity.Quantitys;
import de.metas.uom.CreateUOMConversionRequest;
import de.metas.uom.IUOMConversionDAO;
import de.metas.uom.UOMPrecision;
import de.metas.uom.UomId;
import de.metas.util.Services;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_UOM;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.PPOrderBOMLineId;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReceiveAsIssuedQtyCalculatorTest
{
	private static final PPOrderBOMLineId CP_ID = PPOrderBOMLineId.ofRepoId(100);
	private static final PPOrderBOMLineId RAW1 = PPOrderBOMLineId.ofRepoId(101);
	private static final PPOrderBOMLineId RAW2 = PPOrderBOMLineId.ofRepoId(102);
	private static final PPOrderBOMLineId RAW3 = PPOrderBOMLineId.ofRepoId(103);
	private static final PPOrderBOMLineId VA = PPOrderBOMLineId.ofRepoId(104);
	private static final PPOrderBOMLineId PK_LINE = PPOrderBOMLineId.ofRepoId(106);

	private ReceiveAsIssuedService service;
	private IUOMConversionDAO uomConversionDAO;
	private I_C_UOM kg;
	private I_C_UOM pce;
	private I_C_UOM stk;
	private ProductId rawProductId;
	private ProductId cheesePceProductId;
	private ProductId coProductId;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		uomConversionDAO = Services.get(IUOMConversionDAO.class);
		service = ReceiveAsIssuedService.newInstanceForUnitTesting();
		kg = BusinessTestHelper.createUomKg();
		pce = BusinessTestHelper.createUomPCE();
		stk = BusinessTestHelper.createUOM("Stk", 0);
		rawProductId = BusinessTestHelper.createProductId("raw", kg);
		cheesePceProductId = BusinessTestHelper.createProductId("cheesePce", pce);
		coProductId = BusinessTestHelper.createProductId("rework", kg);
	}

	private void conversion(final ProductId productId, final I_C_UOM from, final I_C_UOM to, final String multiplier)
	{
		uomConversionDAO.createUOMConversion(CreateUOMConversionRequest.builder()
				.productId(productId)
				.fromUomId(UomId.ofRepoId(from.getC_UOM_ID()))
				.toUomId(UomId.ofRepoId(to.getC_UOM_ID()))
				.fromToMultiplier(new BigDecimal(multiplier))
				.build());
	}

	private ReceiveAsIssuedLine cp(final String qtyPerFG, final I_C_UOM uom)
	{
		return line(CP_ID, coProductId, BOMComponentType.CoProduct, qtyPerFG, uom, true);
	}

	private ReceiveAsIssuedLine cp(final String qtyPerFG)
	{
		return cp(qtyPerFG, kg);
	}

	private ReceiveAsIssuedLine raw(final PPOrderBOMLineId id, final String qtyPerFG)
	{
		return line(id, rawProductId, BOMComponentType.Component, qtyPerFG, kg, false);
	}

	private ReceiveAsIssuedLine line(final PPOrderBOMLineId id, final ProductId productId, final BOMComponentType type, final String qtyPerFG, final I_C_UOM uom, final boolean receiveAsIssued)
	{
		return line(id, productId, type, qtyPerFG, uom, receiveAsIssued, null);
	}

	private ReceiveAsIssuedLine line(final PPOrderBOMLineId id, final ProductId productId, final BOMComponentType type, final String qtyPerFG, final I_C_UOM uom, final boolean receiveAsIssued, final String variantGroup)
	{
		return ReceiveAsIssuedLine.builder()
				.variantGroup(variantGroup)
				.id(id)
				.productId(productId)
				.componentType(type)
				.qtyPerFinishedGood(Quantity.of(new BigDecimal(qtyPerFG), uom))
				.receiveAsIssued(receiveAsIssued)
				.build();
	}

	private Map<PPOrderBOMLineId, Quantity> issued(final I_C_UOM uom, final Object... idAndQty)
	{
		final Map<PPOrderBOMLineId, Quantity> map = new HashMap<>();
		for (int i = 0; i < idAndQty.length; i += 2)
		{
			map.put((PPOrderBOMLineId)idAndQty[i], Quantity.of(new BigDecimal((String)idAndQty[i + 1]), uom));
		}
		return map;
	}

	private ReceiveAsIssuedQtyCalculator.ReceiveAsIssuedQtyCalculatorBuilder calc(
			final ReceiveAsIssuedLine coProduct,
			final Map<PPOrderBOMLineId, Quantity> issued,
			final String alreadyReceived,
			final ReceiveAsIssuedLine... otherLines)
	{
		final List<ReceiveAsIssuedLine> all = new ArrayList<>(Arrays.asList(otherLines));
		all.add(coProduct);
		return ReceiveAsIssuedQtyCalculator.builder()
				.lines(ReceiveAsIssuedLines.of(all))
				.coProductLine(coProduct)
				.issuedQtyByLineId(issued)
				.alreadyReceived(Quantity.of(new BigDecimal(alreadyReceived), uomOf(coProduct)))
				.precision(UOMPrecision.ofInt(3))
				.receiveAsIssuedService(service);
	}

	private I_C_UOM uomOf(final ReceiveAsIssuedLine line)
	{
		return line.getQtyPerFinishedGood().getUOM();
	}

	private static void assertQty(final Quantity actual, final String expected)
	{
		assertThat(actual.toBigDecimal()).isEqualByComparingTo(expected);
	}

	@Test
	void singleIssue_120kg_gives20()
	{
		assertQty(calc(cp("-20"), issued(kg, RAW1, "120"), "0", raw(RAW1, "120")).build().computeQtyToReceiveNow(), "20.000");
	}

	@Test
	void oneWheel_35_4_gives5_9()
	{
		assertQty(calc(cp("-20"), issued(kg, RAW1, "35.4"), "0", raw(RAW1, "120")).build().computeQtyToReceiveNow(), "5.900");
	}

	@Test
	void cumulative_secondIssueGetsDifference()
	{
		final Quantity first = calc(cp("-20"), issued(kg, RAW1, "35.4"), "0", raw(RAW1, "120")).build().computeQtyToReceiveNow();
		assertQty(first, "5.900");
		final Quantity second = calc(cp("-20"), issued(kg, RAW1, "65.4"), first.toBigDecimal().toPlainString(), raw(RAW1, "120")).build().computeQtyToReceiveNow();
		assertQty(second, "5.000");
	}

	@Test
	void rounding_halfUp_onceOnTotal()
	{
		// 10.0003 * 20 / 120 = 1.66671666... -> 1.667
		assertQty(calc(cp("-20"), issued(kg, RAW1, "10.0003"), "0", raw(RAW1, "120")).build().computeQtyToReceiveNow(), "1.667");

		// three issues of 1/3 each: the sum of the receipts is the rounded total, not the sum of rounded shares
		final String third = "3.33343333333"; // 1/3 of 10.0003
		BigDecimal received = BigDecimal.ZERO;
		BigDecimal issuedSoFar = BigDecimal.ZERO;
		for (int i = 0; i < 3; i++)
		{
			issuedSoFar = issuedSoFar.add(new BigDecimal(third));
			final Quantity now = calc(cp("-20"), issued(kg, RAW1, issuedSoFar.toPlainString()), received.toPlainString(), raw(RAW1, "120")).build().computeQtyToReceiveNow();
			received = received.add(now.toBigDecimal());
		}
		// 10.00029999999 * 20 / 120 = 1.66671666... -> 1.667
		assertThat(received).isEqualByComparingTo("1.667");
	}

	@Test
	void alreadyReceivedAboveTarget_returnsZero()
	{
		assertQty(calc(cp("-20"), issued(kg, RAW1, "60"), "12", raw(RAW1, "120")).build().computeQtyToReceiveNow(), "0");
	}

	@Test
	void threeRawLines_inRatio_equalsOneLine()
	{
		final Quantity three = calc(cp("-20"), issued(kg, RAW1, "60", RAW2, "30", RAW3, "30"), "0", raw(RAW1, "60"), raw(RAW2, "30"), raw(RAW3, "30")).build().computeQtyToReceiveNow();
		final Quantity one = calc(cp("-20"), issued(kg, RAW1, "120"), "0", raw(RAW1, "120")).build().computeQtyToReceiveNow();
		assertQty(three, "20.000");
		assertThat(three.toBigDecimal()).isEqualByComparingTo(one.toBigDecimal());
	}

	@Test
	void offRatio_followsSum()
	{
		assertQty(calc(cp("-20"), issued(kg, RAW1, "60"), "0", raw(RAW1, "60"), raw(RAW2, "30"), raw(RAW3, "30")).build().computeQtyToReceiveNow(), "10.000");
	}

	@Test
	void variantIssue_countsInNumeratorNotDenominator()
	{
		final ReceiveAsIssuedLine raw1 = line(RAW1, rawProductId, BOMComponentType.Component, "60", kg, false, "01");
		final ReceiveAsIssuedLine variant = line(VA, rawProductId, BOMComponentType.Variant, "30", kg, false, "01");
		final Quantity qty = calc(cp("-20"), issued(kg, RAW1, "60", RAW2, "30", RAW3, "30", VA, "30"), "0",
				raw1, raw(RAW2, "30"), raw(RAW3, "30"), variant).build().computeQtyToReceiveNow();
		// (120 + 30) * 20 / 120 = 25 = 20 + 5
		assertQty(qty, "25.000");
	}

	@Test
	void zeroCoProductQty_returnsZero_noError()
	{
		assertQty(calc(cp("0"), issued(kg, RAW1, "120"), "0", raw(RAW1, "120")).build().computeQtyToReceiveNow(), "0");
	}

	@Test
	void mixedPercentageAndQuantityLines_areAlreadyResolvedToQtyPerFinishedGood()
	{
		// what a percentage line resolves to (-0.8 kg) and a quantity line (4.8 kg) are plain quantities per finished good: 120 * 0.8 / 4.8 = 20
		assertQty(calc(cp("-0.8"), issued(kg, RAW1, "120"), "0", raw(RAW1, "4.8")).build().computeQtyToReceiveNow(), "20.000");
	}

	// ---- raw lines in another UOM than the co-product line (convert with the product's UOM conversion)

	@Test
	void rawInPieces_coProductInKg_convertsPiecesToKg()
	{
		// cheese 2 PCE per finished good, 1 PCE = 35 kg; rework -10 kg per finished good; one wheel (1 PCE = 35 kg nominal) issued
		conversion(cheesePceProductId, pce, kg, "35");
		final ReceiveAsIssuedLine cheese = line(RAW1, cheesePceProductId, BOMComponentType.Component, "2", pce, false);
		// issued qty arrives in the co-product line's UOM: 1 PCE = 35 kg; 35 * 10 / (2 PCE = 70 kg) = 5 kg
		assertQty(calc(cp("-10"), issued(kg, RAW1, "35"), "0", cheese).build().computeQtyToReceiveNow(), "5.000");
	}

	@Test
	void manySmallIssuesInPieces_roundedOnceOnTheCumulativeTotal()
	{
		// 1 PCE = 0.0004 kg. Each issue is 1 PCE (MovementQty scale 0): converted on its own it would round to 0.000 kg at the precision of kg (3).
		// 2500 issues = 1 kg, so 1 * 10 / 4 (4 kg per finished good) = 2.5 kg
		conversion(cheesePceProductId, pce, kg, "0.0004");
		final ReceiveAsIssuedLine cheese = line(RAW1, cheesePceProductId, BOMComponentType.Component, "10000", pce, false);
		final UomId kgId = UomId.ofRepoId(kg.getC_UOM_ID());
		final ReceiveAsIssuedLine coProduct = cp("-10");

		final Quantity onePiece = service.convertToCoProductUom(Quantity.of(BigDecimal.ONE, pce), cheesePceProductId, coProduct);
		assertThat(onePiece.toBigDecimal()).isEqualByComparingTo("0.0004");

		Quantity issuedInKg = Quantitys.zero(kgId);
		for (int i = 0; i < 2500; i++)
		{
			issuedInKg = issuedInKg.add(service.convertToCoProductUom(Quantity.of(BigDecimal.ONE, pce), cheesePceProductId, coProduct));
		}
		assertThat(issuedInKg.toBigDecimal()).isEqualByComparingTo("1");
		assertQty(calc(coProduct, Collections.singletonMap(RAW1, issuedInKg), "0", cheese).build().computeQtyToReceiveNow(), "2.500");
	}

	@Test
	void rawInKg_coProductInKg_noConversionNeeded()
	{
		assertQty(calc(cp("-10"), issued(kg, RAW1, "35"), "0", raw(RAW1, "70")).build().computeQtyToReceiveNow(), "5.000");
	}

	@Test
	void rawInPieces_coProductInPieces_noConversionNeeded()
	{
		final ReceiveAsIssuedLine cheese = line(RAW1, cheesePceProductId, BOMComponentType.Component, "2", pce, false);
		final ReceiveAsIssuedLine coProductPce = line(CP_ID, coProductId, BOMComponentType.CoProduct, "-1", pce, true);
		// 3 PCE issued * 1 / 2 = 1.5 PCE
		assertQty(calc(coProductPce, issued(pce, RAW1, "3"), "0", cheese).build().computeQtyToReceiveNow(), "1.500");
	}

	@Test
	void rawInPieces_noConversion_failsWithClearMessage()
	{
		final ReceiveAsIssuedLine cheese = line(RAW1, cheesePceProductId, BOMComponentType.Component, "2", pce, false);
		assertThatThrownBy(() -> calc(cp("-10"), issued(kg, RAW1, "35"), "0", cheese).build().computeQtyToReceiveNow())
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("cheesePce");
	}

	@Test
	void packingLineInOtherUom_isNotARawLine_noConversionNeeded()
	{
		final ReceiveAsIssuedLine pk = line(PK_LINE, cheesePceProductId, BOMComponentType.Packing, "1", stk, false);
		final Quantity qty = calc(cp("-20"), issued(kg, RAW1, "120", PK_LINE, "7"), "0", raw(RAW1, "120"), pk).build().computeQtyToReceiveNow();
		assertQty(qty, "20.000");
	}

	@Test
	void variantOfComponentInOtherUom_noConversion_fails()
	{
		final ReceiveAsIssuedLine raw1 = line(RAW1, rawProductId, BOMComponentType.Component, "120", kg, false, "01");
		final ReceiveAsIssuedLine variant = line(VA, cheesePceProductId, BOMComponentType.Variant, "1", pce, false, "01");
		assertThatThrownBy(() -> calc(cp("-20"), issued(kg, RAW1, "120"), "0", raw1, variant).build().computeQtyToReceiveNow())
				.isInstanceOf(AdempiereException.class);
	}

	@Test
	void variantOfPackingLine_isNoRawLine_noConversionNeeded_notCounted()
	{
		// a BOM with packing and variant lines in other UOMs: a tray (Packing, group 02) with its Variant in pieces; the raw cheese has no variant group
		final ReceiveAsIssuedLine trayVariant = line(VA, cheesePceProductId, BOMComponentType.Variant, "1", pce, false, "02");
		final Quantity qty = calc(cp("-20"), issued(kg, RAW1, "120", VA, "9"), "0", raw(RAW1, "120"), trayVariant).build().computeQtyToReceiveNow();
		assertQty(qty, "20.000");
	}

	// ---- a raw line without quantity per finished good: no silent zero

	@Test
	void rawComponentWithoutQty_coProductWithQty_fails()
	{
		assertThatThrownBy(() -> calc(cp("-20"), issued(kg, RAW1, "120"), "0", raw(RAW1, "0")).build().computeQtyToReceiveNow())
				.isInstanceOf(AdempiereException.class);
	}

	@Test
	void noComponentLine_coProductWithQty_fails()
	{
		final ReceiveAsIssuedLine variant = line(VA, rawProductId, BOMComponentType.Variant, "30", kg, false);
		assertThatThrownBy(() -> calc(cp("-20"), issued(kg, VA, "30"), "0", variant).build().computeQtyToReceiveNow())
				.isInstanceOf(AdempiereException.class);
	}

	@Test
	void assertCanReceive_sameConditionsAsExecution()
	{
		final ReceiveAsIssuedLine cheese = line(RAW1, cheesePceProductId, BOMComponentType.Component, "2", pce, false);
		final ReceiveAsIssuedLines lines = ReceiveAsIssuedLines.of(Arrays.asList(cheese, cp("-10")));
		assertThatThrownBy(() -> service.assertCanReceive(lines, cp("-10")))
				.isInstanceOf(AdempiereException.class);

		conversion(cheesePceProductId, pce, kg, "35");
		service.assertCanReceive(lines, cp("-10")); // no exception once the conversion exists

		// a co-product line without quantity has nothing to receive: fine even without raw lines
		service.assertCanReceive(ReceiveAsIssuedLines.of(Arrays.asList(cp("0"))), cp("0"));
	}
}
