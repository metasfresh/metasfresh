/*
 * #%L
 * de.metas.manufacturing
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

package de.metas.costing.methods;

import de.metas.acct.AcctSchemaTestHelper;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.api.IAcctSchemaDAO;
import de.metas.ad_reference.ADReferenceService;
import de.metas.business.BusinessTestHelper;
import de.metas.costing.CostAmount;
import de.metas.costing.CostElement;
import de.metas.costing.CostElementId;
import de.metas.costing.CostElementType;
import de.metas.costing.CostPrice;
import de.metas.costing.CostSegment;
import de.metas.costing.CostSegmentAndElement;
import de.metas.costing.CostTypeId;
import de.metas.costing.CostingLevel;
import de.metas.costing.CostingMethod;
import de.metas.costing.CurrentCost;
import de.metas.costing.IProductCostingBL;
import de.metas.costing.impl.CostDetailRepository;
import de.metas.costing.impl.CostDetailService;
import de.metas.costing.impl.CostElementRepository;
import de.metas.costing.impl.CurrentCostsRepository;
import de.metas.currency.CurrencyCode;
import de.metas.currency.CurrencyPrecision;
import de.metas.currency.CurrencyRepository;
import de.metas.currency.impl.PlainCurrencyDAO;
import de.metas.money.CurrencyId;
import de.metas.organization.OrgId;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.quantity.QuantityUOMConverter;
import de.metas.uom.UomId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.mm.attributes.AttributeSetInstanceId;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_CostElement;
import org.compiere.util.Env;
import org.eevolution.api.CostCollectorType;
import org.eevolution.api.IPPCostCollectorBL;
import org.eevolution.api.IPPOrderCostBL;
import org.eevolution.api.PPOrderCost;
import org.eevolution.api.PPOrderCosts;
import org.eevolution.api.PPOrderId;
import org.eevolution.api.PPOrderCostTrxType;
import org.eevolution.api.impl.MockedProductCostingBL;
import org.eevolution.model.I_PP_Cost_Collector;
import org.eevolution.model.I_PP_Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Ground-truth cases for the {@code CostDifferenceDistribution} split math, plus the eligibility gate
 * {@link PPOrderCostDifferenceDistributor#hasOrderCosts(I_PP_Order)}. The resulting cost details and the
 * cost-price move are covered by {@link PPOrderCostDifferenceDistributorCostDetailsTest}.
 */
public class PPOrderCostDifferenceDistributorTest
{
	private final CurrencyId currencyId = CurrencyId.ofRepoId(1);
	private final CurrencyPrecision precision = CurrencyPrecision.ofInt(4);
	private I_C_UOM uomEach;
	private UomId uomEachId;
	private I_C_UOM uomKg;

	private static final AcctSchemaId acctSchemaId = AcctSchemaId.ofRepoId(1);
	private static final CostElementId materialCostElementId = CostElementId.ofRepoId(1);
	private static final ProductId mainProductId = ProductId.ofRepoId(1);
	private static final ProductId coProductId = ProductId.ofRepoId(2);

	private final ClientId orderClientId = ClientId.ofRepoId(1);
	private final OrgId orderOrgId = OrgId.ofRepoId(0);
	private ProductId finishedGoodId;
	private IPPOrderCostBL ppOrderCostBL;

	@BeforeEach
	public void beforeEach()
	{
		AdempiereTestHelper.get().init();
		Env.setClientId(Env.getCtx(), orderClientId);
		Env.setOrgId(Env.getCtx(), orderOrgId);
		ppOrderCostBL = Services.get(IPPOrderCostBL.class);

		uomEach = BusinessTestHelper.createUomEach();
		uomEachId = UomId.ofRepoId(uomEach.getC_UOM_ID());
		uomKg = BusinessTestHelper.createUomKg();
		finishedGoodId = BusinessTestHelper.createProductId("finished good", uomEach);
	}

	private CurrentCost currentCost(final String ownCostPrice, final String currentQty)
	{
		return CurrentCost.builder()
				.costSegment(CostSegment.builder()
						.costingLevel(CostingLevel.Client)
						.acctSchemaId(acctSchemaId)
						.costTypeId(CostTypeId.ofRepoId(1))
						.clientId(ClientId.ofRepoId(1))
						.orgId(OrgId.ofRepoId(1))
						.productId(mainProductId)
						.attributeSetInstanceId(AttributeSetInstanceId.NONE)
						.build())
				.costElement(CostElement.builder()
						.id(materialCostElementId)
						.name("material")
						.costElementType(CostElementType.Material)
						.costingMethod(CostingMethod.AveragePO)
						.clientId(ClientId.ofRepoId(1))
						.build())
				.currencyId(currencyId)
				.precision(precision)
				.uom(uomEach)
				.ownCostPrice(new BigDecimal(ownCostPrice))
				.currentQty(new BigDecimal(currentQty))
				.build();
	}

	@Test
	public void positiveResidual_partlyShipped_spillsToCogs()
	{
		final CostAmountDetailed split = PPOrderCostDifferenceDistributor.computeSplit(
				CostAmount.of(40, currencyId),
				mainProductCostWithAccumulatedQty(10),
				currentCost("30", "8"),
				identityUomConverter());

		assertThat(split.getMainAmt().toBigDecimal()).isEqualTo("40");
		assertThat(split.getCostAdjustmentAmt().toBigDecimal()).isEqualTo("32"); // capitalize 4 x 8
		assertThat(split.getAlreadyShippedAmt().toBigDecimal()).isEqualTo("8");  // spill 4 x 2 -> COGS
	}

	@Test
	public void negativeResidual_fullyInStock_hasNoCogsLeg()
	{
		final CostAmountDetailed split = PPOrderCostDifferenceDistributor.computeSplit(
				CostAmount.of(-40, currencyId),
				mainProductCostWithAccumulatedQty(10),
				currentCost("30", "20"),
				identityUomConverter());

		assertThat(split.getMainAmt().toBigDecimal()).isEqualTo("-40");
		assertThat(split.getCostAdjustmentAmt().toBigDecimal()).isEqualTo("-40"); // all capitalized (qtyInStock == mfd)
		assertThat(split.getAlreadyShippedAmt().toBigDecimal()).isEqualTo("0");
	}

	/**
	 * A co-product made in a different UOM than it is stocked/costed in (e.g. produced in kg, kept in Stk). The
	 * split must convert the accumulated qty into the cost UOM before comparing it against the on-hand qty; without
	 * the conversion {@code min()}/{@code divide()} mix kg with Stk and the write-down throws
	 * {@code QuantitiesUOMNotMatchingExpection}. Same operands as {@link #positiveResidual_partlyShipped_spillsToCogs}
	 * once converted (5 kg x 2 Stk/kg = 10 Stk manufactured, 8 on hand), so the correct split is identical.
	 */
	@Test
	public void differingUom_convertsAccumulatedQtyIntoCostUomBeforeSplitting()
	{
		final CostAmountDetailed split = PPOrderCostDifferenceDistributor.computeSplit(
				CostAmount.of(40, currencyId),
				coProductCostWithAccumulatedQty(5, uomKg), // 5 kg == 10 Stk at 2 Stk/kg
				currentCost("30", "8"),                    // 8 Stk on hand, cost UOM = Stk
				kgToEachConverter(2));

		assertThat(split.getMainAmt().toBigDecimal()).isEqualTo("40");
		assertThat(split.getCostAdjustmentAmt().toBigDecimal()).isEqualTo("32"); // capitalize 4 x 8 Stk
		assertThat(split.getAlreadyShippedAmt().toBigDecimal()).isEqualTo("8");  // spill 4 x 2 Stk -> COGS
	}

	/** The manufactured qty {@code computeSplit} works off is the main-product line's accumulated qty. */
	private PPOrderCost mainProductCostWithAccumulatedQty(final int accumulatedQty)
	{
		return PPOrderCost.builder()
				.trxType(PPOrderCostTrxType.MainProduct)
				.costSegmentAndElement(segment(mainProductId))
				.price(costPrice("30"))
				.accumulatedQty(Quantity.of(accumulatedQty, uomEach))
				.build();
	}

	/** A co-product line whose price and accumulated qty are booked in its document UOM {@code uom} (e.g. kg). */
	private PPOrderCost coProductCostWithAccumulatedQty(final int accumulatedQty, final I_C_UOM uom)
	{
		return PPOrderCost.builder()
				.trxType(PPOrderCostTrxType.CoProduct)
				.costSegmentAndElement(segment(coProductId))
				.price(costPrice("30", UomId.ofRepoId(uom.getC_UOM_ID())))
				.accumulatedQty(Quantity.of(accumulatedQty, uom))
				.build();
	}

	/** Same-UOM cases: the accumulated qty already lives in the cost UOM, so no conversion is applied. */
	private static QuantityUOMConverter identityUomConverter()
	{
		return (qty, productId, targetUOMId) -> qty;
	}

	/**
	 * Converts a kg qty into Stk ({@code uomEach}) at a fixed {@code eachPerKg} factor. Asserts the caller passes the
	 * co-product's own id and the cost UOM as the conversion target, so a regression that converted against the wrong
	 * product rate or the wrong UOM (e.g. the price UOM instead of {@code currentCost.getUomId()}) is caught here.
	 */
	private QuantityUOMConverter kgToEachConverter(final int eachPerKg)
	{
		return (qty, productId, targetUOMId) -> {
			assertThat(productId).isEqualTo(coProductId);
			assertThat(targetUOMId).isEqualTo(uomEachId);
			return Quantity.of(qty.toBigDecimal().multiply(BigDecimal.valueOf(eachPerKg)), uomEach);
		};
	}

	private CostPrice costPrice(final String ownCostPrice)
	{
		return costPrice(ownCostPrice, uomEachId);
	}

	private CostPrice costPrice(final String ownCostPrice, final UomId uomId)
	{
		return CostPrice.builder()
				.ownCostPrice(CostAmount.of(new BigDecimal(ownCostPrice), currencyId))
				.componentsCostPrice(CostAmount.zero(currencyId))
				.uomId(uomId)
				.build();
	}

	private CostSegmentAndElement segment(final ProductId productId)
	{
		return CostSegmentAndElement.builder()
				.costingLevel(CostingLevel.Client)
				.acctSchemaId(acctSchemaId)
				.costTypeId(CostTypeId.ofRepoId(1))
				.clientId(ClientId.ofRepoId(1))
				.orgId(OrgId.ofRepoId(1))
				.productId(productId)
				.attributeSetInstanceId(AttributeSetInstanceId.NONE)
				.costElementId(materialCostElementId)
				.build();
	}

	/** The costing methods whose manufacturing handlers accumulate into {@code PP_Order_Cost}. */
	private enum EligibleCostingMethod
	{
		AveragePO(CostingMethod.AveragePO),
		LastPOPrice(CostingMethod.LastPOPrice),
		MovingAverageInvoice(CostingMethod.MovingAverageInvoice);

		final CostingMethod costingMethod;

		EligibleCostingMethod(@NonNull final CostingMethod costingMethod) {this.costingMethod = costingMethod;}
	}

	@ParameterizedTest
	@EnumSource(EligibleCostingMethod.class)
	public void hasOrderCosts_whenTheAcctSchemaAccumulatesThem(@NonNull final EligibleCostingMethod eligible)
	{
		final PPOrderCostDifferenceDistributor distributor = givenDistributor(eligible.costingMethod, eligible.costingMethod);

		assertThat(distributor.hasOrderCosts(ppOrder())).isTrue();
	}

	@Test
	public void hasNoOrderCosts_whenTheAcctSchemaIsStandardCosting()
	{
		// standard costing values everything at standard and accumulates nothing, so there is no residual to discharge
		final PPOrderCostDifferenceDistributor distributor = givenDistributor(CostingMethod.StandardCosting, CostingMethod.StandardCosting);

		assertThat(distributor.hasOrderCosts(ppOrder())).isFalse();
	}

	/**
	 * The costing method has to come from the accounting schema, not from the product: only a cost element
	 * matching the schema's method is accountable, so a per-M_Product_Category_Acct override would disagree
	 * with what actually posts.
	 */
	@Test
	public void schemaWinsOverProductCategoryOverride_whenTheProductSaysStandardCosting()
	{
		final PPOrderCostDifferenceDistributor distributor = givenDistributor(CostingMethod.AveragePO, CostingMethod.StandardCosting);

		assertThat(distributor.hasOrderCosts(ppOrder())).isTrue();
	}

	@Test
	public void schemaWinsOverProductCategoryOverride_whenTheProductSaysAveragePO()
	{
		final PPOrderCostDifferenceDistributor distributor = givenDistributor(CostingMethod.StandardCosting, CostingMethod.AveragePO);

		assertThat(distributor.hasOrderCosts(ppOrder())).isFalse();
	}

	@Test
	public void distribute_standardCosting_returnsFalse_noCollector()
	{
		final I_M_CostElement standardMaterialCostElement = InterfaceWrapperHelper.newInstanceOutOfTrx(I_M_CostElement.class);
		standardMaterialCostElement.setAD_Org_ID(OrgId.ANY.getRepoId());
		standardMaterialCostElement.setName("Standard Material");
		standardMaterialCostElement.setCostElementType(CostElementType.Material.getCode());
		standardMaterialCostElement.setCostingMethod(CostingMethod.StandardCosting.getCode());
		standardMaterialCostElement.setIsCalculated(false);
		InterfaceWrapperHelper.saveRecord(standardMaterialCostElement);

		final PPOrderCostDifferenceDistributor distributor = givenDistributor(CostingMethod.StandardCosting, CostingMethod.StandardCosting);
		final I_PP_Order ppOrder = ppOrder();
		final PPOrderId ppOrderId = PPOrderId.ofRepoId(ppOrder.getPP_Order_ID());
		givenZeroMainProductOrderCost(ppOrderId, standardMaterialCostElement);

		final boolean distributed = distributor.distribute(ppOrderId);

		assertThat(distributed).isFalse();
		assertThat(Services.get(IQueryBL.class)
				.createQueryBuilder(I_PP_Cost_Collector.class)
				.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_PP_Order_ID, ppOrder.getPP_Order_ID())
				.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_CostCollectorType, CostCollectorType.CostDifferenceDistribution.getCode())
				.create()
				.count())
				.isZero();
	}

	@Nested
	class CreateDistributionIfResidual
	{
		/**
		 * The main product's cost remainder is 0 (post-calculation amount 60 = accumulated amount 60) while the co-product's is 15
		 * (post-calculation amount 40, accumulated amount 25): the distribution must still be created.
		 */
		@Test
		public void createsTheCollector_whenOnlyTheCoProductHasACostRemainder()
		{
			final IPPCostCollectorBL costCollectorsService = Mockito.mock(IPPCostCollectorBL.class);
			Services.registerService(IPPCostCollectorBL.class, costCollectorsService);
			final I_M_CostElement materialCostElement = givenMaterialCostElement(CostingMethod.AveragePO);
			final PPOrderCostDifferenceDistributor distributor = givenDistributor(CostingMethod.AveragePO, CostingMethod.AveragePO);
			final I_PP_Order ppOrder = ppOrder();
			final PPOrderId ppOrderId = PPOrderId.ofRepoId(ppOrder.getPP_Order_ID());
			givenOrderCosts(ppOrderId, materialCostElement, "60", "60", "40", "25");

			final boolean created = distributor.createDistributionIfResidual(ppOrderId);

			assertThat(created).isTrue();
			Mockito.verify(costCollectorsService).createCostDifferenceDistribution(Mockito.any(), Mockito.any());
		}

		/** Nothing to distribute: both the main product's and the co-product's cost remainder are 0. */
		@Test
		public void createsNothing_whenNeitherMainNorCoProductHasACostRemainder()
		{
			final IPPCostCollectorBL costCollectorsService = Mockito.mock(IPPCostCollectorBL.class);
			Services.registerService(IPPCostCollectorBL.class, costCollectorsService);
			final I_M_CostElement materialCostElement = givenMaterialCostElement(CostingMethod.AveragePO);
			final PPOrderCostDifferenceDistributor distributor = givenDistributor(CostingMethod.AveragePO, CostingMethod.AveragePO);
			final I_PP_Order ppOrder = ppOrder();
			final PPOrderId ppOrderId = PPOrderId.ofRepoId(ppOrder.getPP_Order_ID());
			givenOrderCosts(ppOrderId, materialCostElement, "60", "60", "40", "40");

			final boolean created = distributor.createDistributionIfResidual(ppOrderId);

			assertThat(created).isFalse();
			Mockito.verifyNoInteractions(costCollectorsService);
		}
	}

	private I_M_CostElement givenMaterialCostElement(@NonNull final CostingMethod costingMethod)
	{
		final I_M_CostElement materialCostElement = InterfaceWrapperHelper.newInstanceOutOfTrx(I_M_CostElement.class);
		materialCostElement.setAD_Org_ID(OrgId.ANY.getRepoId());
		materialCostElement.setName("Material " + costingMethod);
		materialCostElement.setCostElementType(CostElementType.Material.getCode());
		materialCostElement.setCostingMethod(costingMethod.getCode());
		materialCostElement.setIsCalculated(false);
		InterfaceWrapperHelper.saveRecord(materialCostElement);
		return materialCostElement;
	}

	/**
	 * Rows of an order whose raw material issue accumulated 100: a main-product row and a co-product row, each with the given post-calculation
	 * amount and accumulated amount in the accounting schema's currency (cost remainder = post-calculation amount - accumulated amount).
	 */
	private void givenOrderCosts(
			@NonNull final PPOrderId ppOrderId,
			@NonNull final I_M_CostElement materialCostElement,
			@NonNull final String mainPostCalculationAmt,
			@NonNull final String mainAccumulatedAmt,
			@NonNull final String coProductPostCalculationAmt,
			@NonNull final String coProductAccumulatedAmt)
	{
		// looked up here, not in a field: the DAO is the one registered by givenDistributor, and registering replaces it only while nothing has used it yet
		final AcctSchemaId orderAcctSchemaId = Services.get(IAcctSchemaDAO.class).getByClientAndOrg(orderClientId, orderOrgId).getId();
		final CostElementId costElementId = CostElementId.ofRepoId(materialCostElement.getM_CostElement_ID());
		final ProductId componentProductId = BusinessTestHelper.createProductId("component", uomEach);
		final ProductId coProductId = BusinessTestHelper.createProductId("co-product", uomEach);

		final ImmutableList.Builder<PPOrderCost> costs = ImmutableList.builder();
		costs.add(orderCost(PPOrderCostTrxType.MaterialIssue, componentProductId, orderAcctSchemaId, costElementId, "100", "100"));
		costs.add(orderCost(PPOrderCostTrxType.MainProduct, finishedGoodId, orderAcctSchemaId, costElementId, mainPostCalculationAmt, mainAccumulatedAmt));
		costs.add(orderCost(PPOrderCostTrxType.CoProduct, coProductId, orderAcctSchemaId, costElementId, coProductPostCalculationAmt, coProductAccumulatedAmt));

		ppOrderCostBL.save(PPOrderCosts.builder()
				.orderId(ppOrderId)
				.costs(costs.build())
				.build());
	}

	private PPOrderCost orderCost(
			@NonNull final PPOrderCostTrxType trxType,
			@NonNull final ProductId productId,
			@NonNull final AcctSchemaId orderAcctSchemaId,
			@NonNull final CostElementId costElementId,
			@NonNull final String postCalculationAmt,
			@NonNull final String accumulatedAmt)
	{
		return PPOrderCost.builder()
				.trxType(trxType)
				.costSegmentAndElement(CostSegmentAndElement.builder()
						.costingLevel(CostingLevel.Client)
						.acctSchemaId(orderAcctSchemaId)
						.costTypeId(CostTypeId.ofRepoId(1))
						.clientId(orderClientId)
						.orgId(orderOrgId)
						.productId(productId)
						.attributeSetInstanceId(AttributeSetInstanceId.NONE)
						.costElementId(costElementId)
						.build())
				.price(CostPrice.builder()
						.ownCostPrice(CostAmount.zero(currencyId))
						.componentsCostPrice(CostAmount.zero(currencyId))
						.uomId(uomEachId)
						.build())
				.accumulatedQty(Quantity.zero(uomEach))
				.accumulatedAmount(CostAmount.of(new BigDecimal(accumulatedAmt), currencyId))
				.postCalculationAmount(CostAmount.of(new BigDecimal(postCalculationAmt), currencyId))
				.build();
	}

	/** Standard costing accumulates nothing, so the order's rows exist (created when the order is posted) but carry a zero residual. */
	private void givenZeroMainProductOrderCost(@NonNull final PPOrderId ppOrderId, @NonNull final I_M_CostElement materialCostElement)
	{
		final AcctSchemaId orderAcctSchemaId = Services.get(IAcctSchemaDAO.class).getByClientAndOrg(orderClientId, orderOrgId).getId();
		final CostElementId costElementId = CostElementId.ofRepoId(materialCostElement.getM_CostElement_ID());
		final ProductId componentProductId = BusinessTestHelper.createProductId("component", uomEach);

		final ImmutableList.Builder<PPOrderCost> costs = ImmutableList.builder();
		for (final Map.Entry<PPOrderCostTrxType, ProductId> trxTypeAndProductId : ImmutableMap.of(
				PPOrderCostTrxType.MaterialIssue, componentProductId,
				PPOrderCostTrxType.MainProduct, finishedGoodId).entrySet())
		{
			costs.add(PPOrderCost.builder()
					.trxType(trxTypeAndProductId.getKey())
					.costSegmentAndElement(CostSegmentAndElement.builder()
							.costingLevel(CostingLevel.Client)
							.acctSchemaId(orderAcctSchemaId)
							.costTypeId(CostTypeId.ofRepoId(1))
							.clientId(orderClientId)
							.orgId(orderOrgId)
							.productId(trxTypeAndProductId.getValue())
							.attributeSetInstanceId(AttributeSetInstanceId.NONE)
							.costElementId(costElementId)
							.build())
					.price(CostPrice.builder()
							.ownCostPrice(CostAmount.zero(currencyId))
							.componentsCostPrice(CostAmount.zero(currencyId))
							.uomId(uomEachId)
							.build())
					.accumulatedQty(Quantity.zero(uomEach))
					.accumulatedAmount(CostAmount.zero(currencyId))
					.build());
		}

		final PPOrderCosts orderCosts = PPOrderCosts.builder()
				.orderId(ppOrderId)
				.costs(costs.build())
				.build();
		orderCosts.updatePostCalculationAmounts(precision);
		Services.get(IPPOrderCostBL.class).save(orderCosts);
	}

	/**
	 * The {@code productCostingMethod} is what {@code IProductCostingBL} answers, i.e. the per-product-category
	 * override. Both services have to be registered before the distributor is built: it resolves them in field
	 * initializers, and {@code registerAcctSchemaDAOWhichAlwaysProvides} refuses to replace an already-used DAO.
	 */
	private PPOrderCostDifferenceDistributor givenDistributor(
			@NonNull final CostingMethod acctSchemaCostingMethod,
			@NonNull final CostingMethod productCostingMethod)
	{
		Services.registerService(IProductCostingBL.class, new MockedProductCostingBL(CostingLevel.Client, productCostingMethod));

		AcctSchemaTestHelper.registerAcctSchemaDAOWhichAlwaysProvides(
				AcctSchemaTestHelper.newAcctSchema()
						.costingLevel(CostingLevel.Client)
						.costingMethod(acctSchemaCostingMethod)
						.currencyId(PlainCurrencyDAO.createCurrencyId(CurrencyCode.EUR))
						.build());

		final CostElementRepository costElementRepo = new CostElementRepository(ADReferenceService.newMocked());
		return new PPOrderCostDifferenceDistributor(
				costElementRepo,
				new CostingMethodHandlerUtils(
						new CurrencyRepository(),
						new CurrentCostsRepository(costElementRepo),
						new CostDetailService(new CostDetailRepository(), costElementRepo)));
	}

	private I_PP_Order ppOrder()
	{
		final I_PP_Order ppOrder = InterfaceWrapperHelper.newInstance(I_PP_Order.class);
		InterfaceWrapperHelper.setValue(ppOrder, I_PP_Order.COLUMNNAME_AD_Client_ID, orderClientId.getRepoId());
		ppOrder.setAD_Org_ID(orderOrgId.getRepoId());
		ppOrder.setM_Product_ID(finishedGoodId.getRepoId());
		InterfaceWrapperHelper.saveRecord(ppOrder);
		return ppOrder;
	}
}
