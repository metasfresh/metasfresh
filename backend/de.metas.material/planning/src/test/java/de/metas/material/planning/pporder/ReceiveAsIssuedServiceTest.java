package de.metas.material.planning.pporder;

import de.metas.business.BusinessTestHelper;
import de.metas.product.ProductId;
import de.metas.uom.CreateUOMConversionRequest;
import de.metas.uom.IUOMConversionDAO;
import de.metas.uom.UomId;
import de.metas.util.Services;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_UOM;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.model.I_PP_Product_BOM;
import org.eevolution.model.I_PP_Product_BOMLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The BOM verification ({@code PP_Product_BOM_Check}) fails for what would fail when the raw material is issued: a "Receive as issued"
 * co-/by-product line whose raw lines cannot be converted to its UOM, or whose raw lines have no quantity.
 */
class ReceiveAsIssuedServiceTest
{
	@Nested
	class AssertCanReceive
	{
		private ReceiveAsIssuedService service;
		private IUOMConversionDAO uomConversionDAO;
		private I_C_UOM kg;
		private I_C_UOM pce;
		private I_PP_Product_BOM bom;
		private ProductId cheeseProductId;
		private ProductId reworkProductId;

		@BeforeEach
		void beforeEach()
		{
			AdempiereTestHelper.get().init();
			uomConversionDAO = Services.get(IUOMConversionDAO.class);
			service = ReceiveAsIssuedService.newInstanceForUnitTesting();
			kg = BusinessTestHelper.createUomKg();
			pce = BusinessTestHelper.createUomPCE();
			cheeseProductId = BusinessTestHelper.createProductId("cheese", pce);
			reworkProductId = BusinessTestHelper.createProductId("rework", kg);
			final ProductId bomProductId = BusinessTestHelper.createProductId("finishedGood", pce);

			bom = InterfaceWrapperHelper.newInstance(I_PP_Product_BOM.class);
			bom.setM_Product_ID(bomProductId.getRepoId());
			bom.setC_UOM_ID(pce.getC_UOM_ID());
			InterfaceWrapperHelper.save(bom);
		}

		private I_PP_Product_BOMLine line(final ProductId productId, final BOMComponentType type, final BOMComponentIssueMethod issueMethod, final I_C_UOM uom, final String qtyBOM)
		{
			final I_PP_Product_BOMLine line = InterfaceWrapperHelper.newInstance(I_PP_Product_BOMLine.class);
			line.setPP_Product_BOM_ID(bom.getPP_Product_BOM_ID());
			line.setM_Product_ID(productId.getRepoId());
			line.setComponentType(type.getCode());
			line.setIssueMethod(issueMethod.getCode());
			line.setIsQtyPercentage(false);
			line.setQtyBOM(new BigDecimal(qtyBOM));
			line.setC_UOM_ID(uom.getC_UOM_ID());
			InterfaceWrapperHelper.save(line);
			return line;
		}

		private List<I_PP_Product_BOMLine> bomLines(final String cheeseQty, final I_C_UOM cheeseUom, final String reworkQty)
		{
			return Arrays.asList(
					line(cheeseProductId, BOMComponentType.Component, BOMComponentIssueMethod.Backflush, cheeseUom, cheeseQty),
					line(reworkProductId, BOMComponentType.CoProduct, BOMComponentIssueMethod.ReceiveAsIssued, kg, reworkQty));
		}

		private void conversion()
		{
			uomConversionDAO.createUOMConversion(CreateUOMConversionRequest.builder()
					.productId(cheeseProductId)
					.fromUomId(UomId.ofRepoId(pce.getC_UOM_ID()))
					.toUomId(UomId.ofRepoId(kg.getC_UOM_ID()))
					.fromToMultiplier(new BigDecimal("35"))
					.build());
		}

		@Test
		void rawLineInOtherUomWithoutConversion_fails()
		{
			final List<I_PP_Product_BOMLine> lines = bomLines("2", pce, "-10");
			assertThatThrownBy(() -> service.assertCanReceive(bom, lines))
					.isInstanceOf(AdempiereException.class)
					.hasMessageContaining("cheese");
		}

		@Test
		void rawLineInOtherUomWithConversion_ok()
		{
			conversion();
			final List<I_PP_Product_BOMLine> lines = bomLines("2", pce, "-10");
			assertThatCode(() -> service.assertCanReceive(bom, lines)).doesNotThrowAnyException();
		}

		/** the weighed issue converts the catch UOM (kg) to the UOM of the co-product line (box), so the verification has to check that conversion too */
		@Test
		void rawLineWithCatchUomWithoutConversionToCoProductUom_fails()
		{
			final I_C_UOM box = BusinessTestHelper.createUOM("box", null, 0);
			final ProductId boxReworkProductId = BusinessTestHelper.createProductId("reworkInBoxes", box);
			catchUomConversion(kg);
			productConversion(pce, box, "2");
			final List<I_PP_Product_BOMLine> lines = Arrays.asList(
					line(cheeseProductId, BOMComponentType.Component, BOMComponentIssueMethod.Backflush, pce, "2"),
					line(boxReworkProductId, BOMComponentType.CoProduct, BOMComponentIssueMethod.ReceiveAsIssued, box, "-1"));
			assertThatThrownBy(() -> service.assertCanReceive(bom, lines))
					.isInstanceOf(AdempiereException.class)
					.hasMessageContaining("cheese");
		}

		@Test
		void rawLineWithCatchUomWithConversionToCoProductUom_ok()
		{
			final I_C_UOM box = BusinessTestHelper.createUOM("box", null, 0);
			final ProductId boxReworkProductId = BusinessTestHelper.createProductId("reworkInBoxes", box);
			catchUomConversion(kg);
			productConversion(pce, box, "2");
			productConversion(kg, box, "0.1");
			final List<I_PP_Product_BOMLine> lines = Arrays.asList(
					line(cheeseProductId, BOMComponentType.Component, BOMComponentIssueMethod.Backflush, pce, "2"),
					line(boxReworkProductId, BOMComponentType.CoProduct, BOMComponentIssueMethod.ReceiveAsIssued, box, "-1"));
			assertThatCode(() -> service.assertCanReceive(bom, lines)).doesNotThrowAnyException();
		}

		private void catchUomConversion(final I_C_UOM catchUom)
		{
			uomConversionDAO.createUOMConversion(CreateUOMConversionRequest.builder()
					.productId(cheeseProductId)
					.fromUomId(UomId.ofRepoId(pce.getC_UOM_ID()))
					.toUomId(UomId.ofRepoId(catchUom.getC_UOM_ID()))
					.fromToMultiplier(new BigDecimal("3"))
					.catchUOMForProduct(true)
					.build());
		}

		private void productConversion(final I_C_UOM from, final I_C_UOM to, final String multiplier)
		{
			uomConversionDAO.createUOMConversion(CreateUOMConversionRequest.builder()
					.productId(cheeseProductId)
					.fromUomId(UomId.ofRepoId(from.getC_UOM_ID()))
					.toUomId(UomId.ofRepoId(to.getC_UOM_ID()))
					.fromToMultiplier(new BigDecimal(multiplier))
					.build());
		}

		@Test
		void rawLineWithoutQuantity_coProductWithQuantity_fails()
		{
			conversion();
			final List<I_PP_Product_BOMLine> lines = bomLines("0", pce, "-10");
			assertThatThrownBy(() -> service.assertCanReceive(bom, lines))
					.isInstanceOf(AdempiereException.class);
		}

		@Test
		void coProductLineWithoutQuantity_ok()
		{
			final List<I_PP_Product_BOMLine> lines = bomLines("0", pce, "0");
			assertThatCode(() -> service.assertCanReceive(bom, lines)).doesNotThrowAnyException();
		}

		@Test
		void bomWithoutReceiveAsIssuedLine_notChecked()
		{
			// raw line in pieces without any conversion: irrelevant without a "Receive as issued" line
			final List<I_PP_Product_BOMLine> lines = Arrays.asList(line(cheeseProductId, BOMComponentType.Component, BOMComponentIssueMethod.Backflush, pce, "2"));
			assertThatCode(() -> service.assertCanReceive(bom, lines)).doesNotThrowAnyException();
		}

		/** a percentage line is converted to the UOM of the finished good, which fails without a conversion */
		private I_PP_Product_BOMLine percentageLine(final ProductId productId, final BOMComponentType type, final BOMComponentIssueMethod issueMethod, final I_C_UOM uom, final String qtyBatch)
		{
			final I_PP_Product_BOMLine line = line(productId, type, issueMethod, uom, "0");
			line.setIsQtyPercentage(true);
			line.setQtyBatch(new BigDecimal(qtyBatch));
			InterfaceWrapperHelper.save(line);
			return line;
		}

		@Test
		void bomWithoutReceiveAsIssuedLine_percentageLineWithoutConversion_notChecked()
		{
			// percentage line in kg of a finished good in pieces, no conversion: fails when its quantity is computed, so it must not be computed
			final List<I_PP_Product_BOMLine> lines = Arrays.asList(percentageLine(cheeseProductId, BOMComponentType.Component, BOMComponentIssueMethod.Backflush, kg, "120"));
			assertThatCode(() -> service.assertCanReceive(bom, lines)).doesNotThrowAnyException();
		}

		@Test
		void packingLineWithoutConversion_isNotComputed()
		{
			conversion();
			final ProductId packingProductId = BusinessTestHelper.createProductId("packing", pce);
			final List<I_PP_Product_BOMLine> lines = Arrays.asList(
					line(cheeseProductId, BOMComponentType.Component, BOMComponentIssueMethod.Backflush, pce, "2"),
					line(reworkProductId, BOMComponentType.CoProduct, BOMComponentIssueMethod.ReceiveAsIssued, kg, "-10"),
					percentageLine(packingProductId, BOMComponentType.Packing, BOMComponentIssueMethod.Backflush, kg, "5"));
			assertThatCode(() -> service.assertCanReceive(bom, lines)).doesNotThrowAnyException();
		}
	}
}
