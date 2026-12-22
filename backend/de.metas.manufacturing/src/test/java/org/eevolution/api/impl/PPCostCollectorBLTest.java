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

package org.eevolution.api.impl;

import com.google.common.collect.ImmutableList;
import de.metas.material.planning.pporder.IPPOrderBOMDAO;
import de.metas.product.ProductId;
import de.metas.util.Services;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.CostCollectorType;
import org.eevolution.model.I_PP_Cost_Collector;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.eevolution.model.X_PP_Product_BOMLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code isIssuedLikeComponent}: true for a component issue and for a {@link CostCollectorType#MethodChangeVariance} on a component BOM line;
 * false on a co-product / by-product line, without a BOM line, and for other types.
 * <p>
 * Also {@code extractCostCollectorTypeToUseForComponentIssue}: the cost collector type of a co/by-product receipt and of a component issue with zero qty.
 */
class PPCostCollectorBLTest
{
	private static final ProductId PRODUCT_ID = ProductId.ofRepoId(1_000_000);

	private IPPOrderBOMDAO ppOrderBOMDAO;
	private PPCostCollectorBL costCollectorBL;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		ppOrderBOMDAO = Services.get(IPPOrderBOMDAO.class);
		costCollectorBL = new PPCostCollectorBL();
	}

	@Test
	void componentIssue_isIssuedLikeComponent()
	{
		assertThat(costCollectorBL.isIssuedLikeComponent(costCollector(CostCollectorType.ComponentIssue, null))).isTrue();
	}

	@Test
	void methodChangeVariance_onComponentLine_isIssuedLikeComponent()
	{
		final I_PP_Order_BOMLine bomLine = bomLine(BOMComponentType.Component);

		assertThat(costCollectorBL.isIssuedLikeComponent(costCollector(CostCollectorType.MethodChangeVariance, bomLine))).isTrue();
	}

	@ParameterizedTest
	@EnumSource(value = BOMComponentType.class, names = { "CoProduct", "ByProduct" })
	void methodChangeVariance_onCoOrByProductLine_isNotIssuedLikeComponent(final BOMComponentType componentType)
	{
		final I_PP_Order_BOMLine bomLine = bomLine(componentType);

		assertThat(costCollectorBL.isIssuedLikeComponent(costCollector(CostCollectorType.MethodChangeVariance, bomLine))).isFalse();
	}

	@Test
	void methodChangeVariance_withoutBOMLine_isNotIssuedLikeComponent()
	{
		assertThat(costCollectorBL.isIssuedLikeComponent(costCollector(CostCollectorType.MethodChangeVariance, null))).isFalse();
	}

	@Test
	void otherTypes_areNotIssuedLikeComponent()
	{
		final I_PP_Order_BOMLine bomLine = bomLine(BOMComponentType.Component);

		assertThat(costCollectorBL.isIssuedLikeComponent(costCollector(CostCollectorType.MaterialReceipt, bomLine))).isFalse();
		assertThat(costCollectorBL.isIssuedLikeComponent(costCollector(CostCollectorType.MixVariance, bomLine))).isFalse();
		assertThat(costCollectorBL.isIssuedLikeComponent(costCollector(CostCollectorType.UsageVariance, bomLine))).isFalse();
	}

	private I_PP_Order_BOMLine bomLine(final BOMComponentType componentType)
	{
		final I_PP_Order_BOMLine bomLine = InterfaceWrapperHelper.newInstance(I_PP_Order_BOMLine.class);
		bomLine.setComponentType(componentType.getCode());
		ppOrderBOMDAO.save(bomLine);
		return bomLine;
	}

	private I_PP_Cost_Collector costCollector(final CostCollectorType type, final I_PP_Order_BOMLine bomLine)
	{
		final I_PP_Cost_Collector cc = InterfaceWrapperHelper.newInstance(I_PP_Cost_Collector.class);
		cc.setCostCollectorType(type.getCode());
		if (bomLine != null)
		{
			cc.setPP_Order_BOMLine_ID(bomLine.getPP_Order_BOMLine_ID());
		}
		InterfaceWrapperHelper.saveRecord(cc);
		return cc;
	}

	private I_PP_Order_BOMLine createOrderBOMLine(
			final String componentType,
			final BigDecimal qtyBatch,
			final BigDecimal qtyBOM)
	{
		final I_PP_Order_BOMLine orderBOMLine = InterfaceWrapperHelper.newInstance(I_PP_Order_BOMLine.class);
		orderBOMLine.setM_Product_ID(PRODUCT_ID.getRepoId());
		orderBOMLine.setComponentType(componentType);
		orderBOMLine.setQtyBatch(qtyBatch);
		orderBOMLine.setQtyBOM(qtyBOM);
		InterfaceWrapperHelper.save(orderBOMLine);
		return orderBOMLine;
	}

	/**
	 * A co/by-product RECEIPT whose BOM line has QtyBatch==0 && QtyBOM==0 (a zero-planned "Rework"
	 * co-product yield) must be classified as {@link CostCollectorType#MixVariance} so it enters the
	 * co-product capitalization path -- NOT {@link CostCollectorType#MethodChangeVariance}, which would
	 * expense the stocked co-product value instead of capitalizing it.
	 * <p>
	 * A co/by-product receipt shall ALWAYS be MixVariance, so {@code isCoOrByProduct} must win over
	 * {@code isMethodChangeVariance} (the latter being QtyBatch==0 && QtyBOM==0) for such a line.
	 */
	@Test
	void coProductReceipt_withZeroQtyBatchAndQtyBOM_isMixVariance()
	{
		final I_PP_Order_BOMLine coProductLine = createOrderBOMLine(
				X_PP_Product_BOMLine.COMPONENTTYPE_Co_Product,
				BigDecimal.ZERO,
				BigDecimal.ZERO);

		final CostCollectorType type = PPCostCollectorBL.extractCostCollectorTypeToUseForComponentIssue(coProductLine, PRODUCT_ID);

		assertThat(type).isEqualTo(CostCollectorType.MixVariance);
	}

	/**
	 * Constraint guard: a genuine COMPONENT issue with QtyBatch==0 && QtyBOM==0 is a real unplanned
	 * material method-change variance and MUST still be typed {@link CostCollectorType#MethodChangeVariance}.
	 * The co/by-product fix must not change this.
	 */
	@Test
	void componentIssue_withZeroQtyBatchAndQtyBOM_staysMethodChangeVariance()
	{
		final I_PP_Order_BOMLine componentLine = createOrderBOMLine(
				X_PP_Product_BOMLine.COMPONENTTYPE_Component,
				BigDecimal.ZERO,
				BigDecimal.ZERO);

		final CostCollectorType type = PPCostCollectorBL.extractCostCollectorTypeToUseForComponentIssue(componentLine, PRODUCT_ID);

		assertThat(type).isEqualTo(CostCollectorType.MethodChangeVariance);
	}

	/**
	 * Which type the issue on a Variant line without quantity gets depends on the other lines of its order.
	 */
	@Nested
	class variantLineWithoutQuantity
	{
		private final I_PP_Order_BOMLine componentLine = line(X_PP_Product_BOMLine.COMPONENTTYPE_Component, "1.2", "01", BOMComponentIssueMethod.Issue);
		private final I_PP_Order_BOMLine packingLine = line(X_PP_Product_BOMLine.COMPONENTTYPE_Packing, "1", "02", BOMComponentIssueMethod.IssueOnlyForReceived);
		private final I_PP_Order_BOMLine receiveAsIssuedLine = line(X_PP_Product_BOMLine.COMPONENTTYPE_Co_Product, "-0.2", null, BOMComponentIssueMethod.ReceiveAsIssued);
		private final I_PP_Order_BOMLine backflushCoProductLine = line(X_PP_Product_BOMLine.COMPONENTTYPE_Co_Product, "-0.2", null, BOMComponentIssueMethod.Backflush);
		private final I_PP_Order_BOMLine rawVariantLine = line(X_PP_Product_BOMLine.COMPONENTTYPE_Variant, "0", "01", BOMComponentIssueMethod.Issue);
		private final I_PP_Order_BOMLine packingVariantLine = line(X_PP_Product_BOMLine.COMPONENTTYPE_Variant, "0", "02", BOMComponentIssueMethod.Issue);

		private I_PP_Order_BOMLine line(final String componentType, final String qtyBOM, final String variantGroup, final BOMComponentIssueMethod issueMethod)
		{
			final I_PP_Order_BOMLine line = createOrderBOMLine(componentType, BigDecimal.ZERO, new BigDecimal(qtyBOM));
			line.setVariantGroup(variantGroup);
			line.setIssueMethod(issueMethod.getCode());
			return line;
		}

		private CostCollectorType extractType(final I_PP_Order_BOMLine issuedLine, final ProductId productId, final I_PP_Order_BOMLine... orderBOMLines)
		{
			return PPCostCollectorBL.extractCostCollectorTypeToUseForComponentIssue(issuedLine, productId, () -> ImmutableList.copyOf(orderBOMLines));
		}

		@Test
		void orderWithReceiveAsIssuedLine_isComponentIssue()
		{
			assertThat(extractType(rawVariantLine, PRODUCT_ID, componentLine, rawVariantLine, receiveAsIssuedLine)).isEqualTo(CostCollectorType.ComponentIssue);
		}

		@Test
		void orderWithoutReceiveAsIssuedLine_isMethodChangeVariance()
		{
			assertThat(extractType(rawVariantLine, PRODUCT_ID, componentLine, rawVariantLine, backflushCoProductLine)).isEqualTo(CostCollectorType.MethodChangeVariance);
		}

		@Test
		void variantOfPackingLine_isComponentIssue()
		{
			assertThat(extractType(packingVariantLine, PRODUCT_ID, componentLine, packingLine, packingVariantLine, receiveAsIssuedLine)).isEqualTo(CostCollectorType.ComponentIssue);
		}

		@Test
		void otherProductIssued_isMethodChangeVariance()
		{
			final ProductId otherProductId = ProductId.ofRepoId(PRODUCT_ID.getRepoId() + 1);

			assertThat(extractType(rawVariantLine, otherProductId, componentLine, rawVariantLine, receiveAsIssuedLine)).isEqualTo(CostCollectorType.MethodChangeVariance);
		}

		@Test
		void componentLineWithoutQuantity_isMethodChangeVariance()
		{
			final I_PP_Order_BOMLine componentLineWithoutQty = line(X_PP_Product_BOMLine.COMPONENTTYPE_Component, "0", null, BOMComponentIssueMethod.Issue);

			assertThat(extractType(componentLineWithoutQty, PRODUCT_ID, componentLine, componentLineWithoutQty, receiveAsIssuedLine)).isEqualTo(CostCollectorType.MethodChangeVariance);
		}
	}
}
