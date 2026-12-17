package de.metas.material.planning.pporder;

import com.google.common.collect.ImmutableMap;
import de.metas.uom.UomId;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.PPOrderBOMLineId;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class ReceiveAsIssuedQtyCalculatorTest
{
	private static final UomId KG = UomId.ofRepoId(1);
	private static final UomId PCE = UomId.ofRepoId(2);
	private static final UomId STK = UomId.ofRepoId(3);

	private static final PPOrderBOMLineId CP_ID = PPOrderBOMLineId.ofRepoId(100);
	private static final PPOrderBOMLineId RAW1 = PPOrderBOMLineId.ofRepoId(101);
	private static final PPOrderBOMLineId RAW2 = PPOrderBOMLineId.ofRepoId(102);
	private static final PPOrderBOMLineId RAW3 = PPOrderBOMLineId.ofRepoId(103);
	private static final PPOrderBOMLineId VA = PPOrderBOMLineId.ofRepoId(104);
	private static final PPOrderBOMLineId PCE_LINE = PPOrderBOMLineId.ofRepoId(105);
	private static final PPOrderBOMLineId PK_LINE = PPOrderBOMLineId.ofRepoId(106);

	private static ReceiveAsIssuedLine percentLine(final PPOrderBOMLineId id, final BOMComponentType type, final String percent, final UomId uomId)
	{
		return ReceiveAsIssuedLine.builder().id(id).componentType(type).qtyPercentage(true).qtyBatch(new BigDecimal(percent)).uomId(uomId).build();
	}

	private static ReceiveAsIssuedLine cp(final String percent)
	{
		return percentLine(CP_ID, BOMComponentType.CoProduct, percent, KG);
	}

	private static ReceiveAsIssuedLine raw(final PPOrderBOMLineId id, final String percent)
	{
		return percentLine(id, BOMComponentType.Component, percent, KG);
	}

	private static Map<PPOrderBOMLineId, BigDecimal> issued(final Object... idAndQty)
	{
		final Map<PPOrderBOMLineId, BigDecimal> map = new HashMap<>();
		for (int i = 0; i < idAndQty.length; i += 2)
		{
			map.put((PPOrderBOMLineId)idAndQty[i], new BigDecimal((String)idAndQty[i + 1]));
		}
		return map;
	}

	private static ReceiveAsIssuedQtyCalculator.ReceiveAsIssuedQtyCalculatorBuilder calc(
			final ReceiveAsIssuedLine coProduct,
			final List<ReceiveAsIssuedLine> lines,
			final Map<PPOrderBOMLineId, BigDecimal> issued,
			final String alreadyReceived)
	{
		return ReceiveAsIssuedQtyCalculator.builder()
				.coProductLine(coProduct)
				.orderBOMLines(lines)
				.issuedQtyByLineId(issued)
				.alreadyReceived(new BigDecimal(alreadyReceived))
				.precision(3);
	}

	private static List<ReceiveAsIssuedLine> lines(final ReceiveAsIssuedLine... lines)
	{
		return new ArrayList<>(Arrays.asList(lines));
	}

	private static void assertQty(final BigDecimal actual, final String expected)
	{
		assertThat(actual).isEqualByComparingTo(expected);
	}

	@Test
	void singleIssue_120kg_gives20()
	{
		final ReceiveAsIssuedLine cp = cp("-20");
		final BigDecimal qty = calc(cp, lines(raw(RAW1, "120"), cp), issued(RAW1, "120"), "0").build().computeQtyToReceiveNow();
		assertQty(qty, "20.000");
	}

	@Test
	void oneWheel_35_4_gives5_9()
	{
		final ReceiveAsIssuedLine cp = cp("-20");
		final BigDecimal qty = calc(cp, lines(raw(RAW1, "120"), cp), issued(RAW1, "35.4"), "0").build().computeQtyToReceiveNow();
		assertQty(qty, "5.900");
	}

	@Test
	void cumulative_secondIssueGetsDifference()
	{
		final ReceiveAsIssuedLine cp = cp("-20");
		final List<ReceiveAsIssuedLine> lines = lines(raw(RAW1, "120"), cp);
		final BigDecimal first = calc(cp, lines, issued(RAW1, "35.4"), "0").build().computeQtyToReceiveNow();
		assertQty(first, "5.900");
		final BigDecimal second = calc(cp, lines, issued(RAW1, "65.4"), first.toPlainString()).build().computeQtyToReceiveNow();
		assertQty(second, "5.000");
	}

	@Test
	void rounding_halfUp_onceOnTotal()
	{
		final ReceiveAsIssuedLine cp = cp("-20");
		final List<ReceiveAsIssuedLine> lines = lines(raw(RAW1, "120"), cp);

		// 10.0003 * 20 / 120 = 1.66671666... -> 1.667
		assertQty(calc(cp, lines, issued(RAW1, "10.0003"), "0").build().computeQtyToReceiveNow(), "1.667");

		// three issues of 1/3 each: the sum of the receipts is the rounded total, not the sum of rounded shares
		final String third = "3.33343333333"; // 1/3 of 10.0003
		BigDecimal received = BigDecimal.ZERO;
		BigDecimal issuedSoFar = BigDecimal.ZERO;
		for (int i = 0; i < 3; i++)
		{
			issuedSoFar = issuedSoFar.add(new BigDecimal(third));
			final BigDecimal now = calc(cp, lines, issued(RAW1, issuedSoFar.toPlainString()), received.toPlainString()).build().computeQtyToReceiveNow();
			received = received.add(now);
		}
		// 10.00029999999 * 20 / 120 = 1.66671666... -> 1.667
		assertQty(received, "1.667");
	}

	@Test
	void alreadyReceivedAboveTarget_returnsZero()
	{
		final ReceiveAsIssuedLine cp = cp("-20");
		final BigDecimal qty = calc(cp, lines(raw(RAW1, "120"), cp), issued(RAW1, "60"), "12").build().computeQtyToReceiveNow();
		assertQty(qty, "0");
	}

	@Test
	void threeRawLines_inRatio_equalsOneLine()
	{
		final ReceiveAsIssuedLine cp = cp("-20");
		final BigDecimal three = calc(cp, lines(raw(RAW1, "60"), raw(RAW2, "30"), raw(RAW3, "30"), cp),
				issued(RAW1, "60", RAW2, "30", RAW3, "30"), "0").build().computeQtyToReceiveNow();
		final BigDecimal one = calc(cp, lines(raw(RAW1, "120"), cp), issued(RAW1, "120"), "0").build().computeQtyToReceiveNow();
		assertQty(three, "20.000");
		assertThat(three).isEqualByComparingTo(one);
	}

	@Test
	void offRatio_followsSum()
	{
		final ReceiveAsIssuedLine cp = cp("-20");
		final BigDecimal qty = calc(cp, lines(raw(RAW1, "60"), raw(RAW2, "30"), raw(RAW3, "30"), cp),
				issued(RAW1, "60"), "0").build().computeQtyToReceiveNow();
		assertQty(qty, "10.000");
	}

	@Test
	void variantIssue_countsInNumeratorNotDenominator()
	{
		final ReceiveAsIssuedLine cp = cp("-20");
		final ReceiveAsIssuedLine variant = percentLine(VA, BOMComponentType.Variant, "30", KG);
		final BigDecimal qty = calc(cp, lines(raw(RAW1, "60"), raw(RAW2, "30"), raw(RAW3, "30"), variant, cp),
				issued(RAW1, "60", RAW2, "30", RAW3, "30", VA, "30"), "0").build().computeQtyToReceiveNow();
		// (120 + 30) * 20 / 120 = 25 = 20 + 5
		assertQty(qty, "25.000");
	}

	@Test
	void otherUomLines_ignored()
	{
		final ReceiveAsIssuedLine cp = cp("-20");
		final ReceiveAsIssuedLine pceCheese = ReceiveAsIssuedLine.builder().id(PCE_LINE).componentType(BOMComponentType.Component)
				.qtyPercentage(false).qtyBOM(new BigDecimal("2")).uomId(PCE).build();
		final ReceiveAsIssuedLine pk = ReceiveAsIssuedLine.builder().id(PK_LINE).componentType(BOMComponentType.Component)
				.qtyPercentage(true).qtyBatch(new BigDecimal("100")).uomId(STK).build();
		final BigDecimal qty = calc(cp, lines(raw(RAW1, "120"), pceCheese, pk, cp), issued(PCE_LINE, "5", PK_LINE, "7"), "0")
				.build().computeQtyToReceiveNow();
		assertQty(qty, "0");

		// and they do not enter the denominator either
		final BigDecimal withRaw = calc(cp, lines(raw(RAW1, "120"), pceCheese, pk, cp), issued(RAW1, "120", PCE_LINE, "5", PK_LINE, "7"), "0")
				.build().computeQtyToReceiveNow();
		assertQty(withRaw, "20.000");
	}

	@Test
	void zeroCoProductQty_returnsZero()
	{
		final ReceiveAsIssuedLine cpZero = ReceiveAsIssuedLine.builder().id(CP_ID).componentType(BOMComponentType.CoProduct)
				.qtyPercentage(true).uomId(KG).build(); // null = 0
		final BigDecimal qty = calc(cpZero, lines(raw(RAW1, "120"), cpZero), issued(RAW1, "120"), "0").build().computeQtyToReceiveNow();
		assertQty(qty, "0");
	}

	@Test
	void noComponentCountingLine_returnsZero()
	{
		final ReceiveAsIssuedLine cp = cp("-20");
		final ReceiveAsIssuedLine variant = percentLine(VA, BOMComponentType.Variant, "30", KG);
		final BigDecimal qty = calc(cp, lines(variant, cp), issued(VA, "30"), "0").build().computeQtyToReceiveNow();
		assertQty(qty, "0");
		assertQty(calc(cp, lines(cp), issued(), "0").build().computeQtyToReceiveNow(), "0");
	}

	@Test
	void samePercentageMode_resolverNeverCalled()
	{
		final ReceiveAsIssuedLine cp = cp("-20");
		final Function<PPOrderBOMLineId, BigDecimal> throwing = id -> {
			throw new AssertionError("resolver must not be called, id=" + id);
		};
		final BigDecimal qty = calc(cp, lines(raw(RAW1, "120"), cp), issued(RAW1, "120"), "0")
				.qtyPerFinishedGoodResolver(throwing).build().computeQtyToReceiveNow();
		assertQty(qty, "20.000");

		// same for the non-percentage mode (QtyBOM)
		final ReceiveAsIssuedLine cpBom = ReceiveAsIssuedLine.builder().id(CP_ID).componentType(BOMComponentType.CoProduct)
				.qtyPercentage(false).qtyBOM(new BigDecimal("-0.2")).uomId(KG).build();
		final ReceiveAsIssuedLine rawBom = ReceiveAsIssuedLine.builder().id(RAW1).componentType(BOMComponentType.Component)
				.qtyPercentage(false).qtyBOM(new BigDecimal("1.2")).uomId(KG).build();
		final BigDecimal qtyBom = calc(cpBom, lines(rawBom, cpBom), issued(RAW1, "120"), "0")
				.qtyPerFinishedGoodResolver(throwing).build().computeQtyToReceiveNow();
		assertQty(qtyBom, "20.000");
	}

	@Test
	void mixedMode_usesResolver()
	{
		// co-product is a percentage line, the raw line is not: only the resolver knows the common unit
		final ReceiveAsIssuedLine cp = cp("-20");
		final ReceiveAsIssuedLine rawBom = ReceiveAsIssuedLine.builder().id(RAW1).componentType(BOMComponentType.Component)
				.qtyPercentage(false).qtyBOM(new BigDecimal("999")).uomId(KG).build(); // QtyBOM deliberately misleading
		final Map<PPOrderBOMLineId, BigDecimal> perFg = ImmutableMap.of(CP_ID, new BigDecimal("-0.8"), RAW1, new BigDecimal("4.8"));
		final BigDecimal qty = calc(cp, lines(rawBom, cp), issued(RAW1, "120"), "0")
				.qtyPerFinishedGoodResolver(perFg::get).build().computeQtyToReceiveNow();
		// 120 * 0.8 / 4.8 = 20
		assertQty(qty, "20.000");
	}

	@Test
	void countsAsRawIssueFor_isComponentOrVariantInTheSameUom()
	{
		assertThat(percentLine(RAW1, BOMComponentType.Component, "100", KG).countsAsRawIssueFor(KG)).isTrue();
		assertThat(percentLine(RAW1, BOMComponentType.Variant, "100", KG).countsAsRawIssueFor(KG)).isTrue();
		assertThat(percentLine(RAW1, BOMComponentType.Component, "100", PCE).countsAsRawIssueFor(KG)).isFalse();
		assertThat(percentLine(RAW1, BOMComponentType.Packing, "100", KG).countsAsRawIssueFor(KG)).isFalse();
		assertThat(percentLine(RAW1, BOMComponentType.CoProduct, "100", KG).countsAsRawIssueFor(KG)).isFalse();
	}
}
