package de.metas.material.planning.pporder.impl;

import de.metas.business.BusinessTestHelper;
import de.metas.product.IssuingToleranceSpec;
import de.metas.product.ProductId;
import de.metas.uom.CreateUOMConversionRequest;
import de.metas.uom.UomId;
import de.metas.util.lang.Percent;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.test.AdempiereTestWatcher;
import org.compiere.model.I_C_UOM;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.PPOrderId;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Component 19.2 kg with an enforced tolerance of 5 %; a Variant without quantity may replace it. */
@ExtendWith(AdempiereTestWatcher.class)
class PPOrderBOMBL_validateBeforeClose_Test
{
	private static final int PP_ORDER_ID = 1;

	private PPOrderBOMBL ppOrderBOMBL;
	private I_C_UOM uomKg;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		ppOrderBOMBL = PPOrderBOMBL.newInstanceForUnitTesting();
		uomKg = BusinessTestHelper.createUOM("Kg", 3);
	}

	@Test
	void nothingIssuedOnTheVariant_tooLittleOnTheComponent()
	{
		final I_PP_Order_BOMLine component = component("1.2");
		variant("0");

		assertThatThrownBy(() -> validateBeforeClose(component))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("CannotIssueLessThan");
	}

	@Test
	void restIssuedOnTheVariant()
	{
		final I_PP_Order_BOMLine component = component("1.2");
		final I_PP_Order_BOMLine variant = variant("18");

		assertThatCode(() -> validateBeforeClose(component)).doesNotThrowAnyException();
		assertThatCode(() -> validateBeforeClose(variant)).doesNotThrowAnyException();
	}

	/** The tolerance refers to the 19.2 kg, no matter on which line they were issued: 18.24 kg are enough. */
	@Test
	void issuedWithinTheTolerance_onlyOnTheVariant()
	{
		final I_PP_Order_BOMLine component = component("0");
		variant("18.5");

		assertThatCode(() -> validateBeforeClose(component)).doesNotThrowAnyException();
	}

	/** 18 kg are less than 19.2 kg - 5 % = 18.24 kg. */
	@Test
	void tooLittleOnBoth()
	{
		final I_PP_Order_BOMLine component = component("0");
		variant("18");

		assertThatThrownBy(() -> validateBeforeClose(component))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("CannotIssueLessThan");
	}

	/** 9 kg, 1 kg = 0.333333333333 Stk, are 2.999999999997 Stk and count as the 3 Stk of the Component. */
	@Test
	void allIssuedOnTheVariant_inAUOMWithPeriodicConversion()
	{
		final I_C_UOM uomStk = BusinessTestHelper.createUOM("Stk", 0);
		final I_PP_Order_BOMLine component = component("0");
		component.setC_UOM_ID(uomStk.getC_UOM_ID());
		component.setQtyRequiered(new BigDecimal("3"));
		InterfaceWrapperHelper.saveRecord(component);
		final I_PP_Order_BOMLine variant = variant("9");
		BusinessTestHelper.createUOMConversion(CreateUOMConversionRequest.builder()
				.productId(ProductId.ofRepoId(variant.getM_Product_ID()))
				.fromUomId(UomId.ofRepoId(uomKg.getC_UOM_ID()))
				.toUomId(UomId.ofRepoId(uomStk.getC_UOM_ID()))
				.fromToMultiplier(new BigDecimal("0.333333333333"))
				.build());

		assertThatCode(() -> validateBeforeClose(component)).doesNotThrowAnyException();
	}

	/** The upper bound still refers to the line's own quantity: 20.16 kg. */
	@Test
	void tooMuchOnTheComponent()
	{
		final I_PP_Order_BOMLine component = component("20.2");
		variant("0");

		assertThatThrownBy(() -> validateBeforeClose(component))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("CannotIssueMoreThan");
	}

	private void validateBeforeClose(final I_PP_Order_BOMLine line)
	{
		ppOrderBOMBL.validateBeforeClose(line, ppOrderBOMBL.getOrderBOMLines(PPOrderId.ofRepoId(PP_ORDER_ID)));
	}

	private I_PP_Order_BOMLine component(final String qtyIssued)
	{
		final I_PP_Order_BOMLine line = line(BOMComponentType.Component, "19.2", qtyIssued);
		ppOrderBOMBL.updateIssuingToleranceSpec(line, IssuingToleranceSpec.ofPercent(Percent.of(5)));
		InterfaceWrapperHelper.saveRecord(line);
		return line;
	}

	private I_PP_Order_BOMLine variant(final String qtyIssued)
	{
		return line(BOMComponentType.Variant, "0", qtyIssued);
	}

	private I_PP_Order_BOMLine line(final BOMComponentType componentType, final String qtyRequired, final String qtyIssued)
	{
		final I_PP_Order_BOMLine line = InterfaceWrapperHelper.newInstance(I_PP_Order_BOMLine.class);
		line.setPP_Order_ID(PP_ORDER_ID);
		line.setComponentType(componentType.getCode());
		line.setVariantGroup("01");
		line.setM_Product_ID(BusinessTestHelper.createProductId(componentType.name(), uomKg).getRepoId());
		line.setC_UOM_ID(uomKg.getC_UOM_ID());
		line.setQtyRequiered(new BigDecimal(qtyRequired));
		line.setQtyDelivered(new BigDecimal(qtyIssued));
		line.setQtyDeliveredActual(new BigDecimal(qtyIssued));
		InterfaceWrapperHelper.saveRecord(line);
		return line;
	}
}
