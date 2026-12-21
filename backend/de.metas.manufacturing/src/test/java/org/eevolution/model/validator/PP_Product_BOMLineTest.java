package org.eevolution.model.validator;

import de.metas.business.BusinessTestHelper;
import de.metas.material.planning.pporder.LiberoException;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Product;
import org.eevolution.api.BOMComponentType;
import org.eevolution.model.I_PP_Product_BOM;
import org.eevolution.model.I_PP_Product_BOMLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.save;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

/**
 * Tests the quantity check of {@link PP_Product_BOMLine}: a co-product line needs a negative quantity,
 * zero and positive quantities are refused with the message {@value #MSG_KEY}.
 * <p>
 * Rework co-product lines are tested in kg, once with an absolute quantity ({@code IsQtyPercentage}=N, {@code QtyBOM})
 * and once with a percentage ({@code IsQtyPercentage}=Y, {@code QtyBatch}).
 */
public class PP_Product_BOMLineTest
{
	private static final String MSG_KEY = "PP_Product_BOMLine_CoProductQtyMustBeNegative";

	private I_C_UOM kg;
	private I_M_Product product;
	private I_PP_Product_BOM bom;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();

		// Install the interceptor under test
		POJOLookupMap.get().addModelValidator(new PP_Product_BOMLine());

		kg = BusinessTestHelper.createUOM("kg", 3, 0);
		product = BusinessTestHelper.createProduct("Finished good", kg);

		bom = newInstance(I_PP_Product_BOM.class);
		bom.setM_Product_ID(product.getM_Product_ID());
		bom.setC_UOM_ID(kg.getC_UOM_ID());
		save(bom);
	}

	private I_PP_Product_BOMLine newLine(final BOMComponentType componentType)
	{
		final I_M_Product lineProduct = BusinessTestHelper.createProduct("Line product", kg);

		final I_PP_Product_BOMLine line = newInstance(I_PP_Product_BOMLine.class);
		line.setPP_Product_BOM_ID(bom.getPP_Product_BOM_ID());
		line.setComponentType(componentType.getCode());
		line.setM_Product_ID(lineProduct.getM_Product_ID());
		line.setC_UOM_ID(kg.getC_UOM_ID());
		line.setLine(10);
		return line;
	}

	private I_PP_Product_BOMLine absoluteQtyLine(final BOMComponentType componentType, final String qtyBOM)
	{
		final I_PP_Product_BOMLine line = newLine(componentType);
		line.setIsQtyPercentage(false);
		line.setQtyBOM(new BigDecimal(qtyBOM));
		return line;
	}

	private I_PP_Product_BOMLine percentQtyLine(final BOMComponentType componentType, final String qtyBatch)
	{
		final I_PP_Product_BOMLine line = newLine(componentType);
		line.setIsQtyPercentage(true);
		line.setQtyBatch(new BigDecimal(qtyBatch));
		return line;
	}

	private void assertRefusedWithMessage(final I_PP_Product_BOMLine line)
	{
		assertThatThrownBy(() -> save(line))
				.isInstanceOf(LiberoException.class)
				.extracting(e -> ((AdempiereException)e).getErrorCode())
				.isEqualTo(MSG_KEY);
	}

	@Test
	public void coProduct_absoluteQty_positive_isRefused()
	{
		assertRefusedWithMessage(absoluteQtyLine(BOMComponentType.CoProduct, "20"));
	}

	@Test
	public void coProduct_absoluteQty_zero_isRefused()
	{
		assertRefusedWithMessage(absoluteQtyLine(BOMComponentType.CoProduct, "0"));
	}

	@Test
	public void coProduct_absoluteQty_negative_isSaved()
	{
		final I_PP_Product_BOMLine line = absoluteQtyLine(BOMComponentType.CoProduct, "-20");
		assertThatCode(() -> save(line)).doesNotThrowAnyException();
		assertThat(line.getPP_Product_BOMLine_ID()).isGreaterThan(0);
	}

	@Test
	public void coProduct_percentQty_positive_isRefused()
	{
		assertRefusedWithMessage(percentQtyLine(BOMComponentType.CoProduct, "20"));
	}

	@Test
	public void coProduct_percentQty_zero_isRefused()
	{
		assertRefusedWithMessage(percentQtyLine(BOMComponentType.CoProduct, "0"));
	}

	@Test
	public void coProduct_percentQty_negative_isSaved()
	{
		final I_PP_Product_BOMLine line = percentQtyLine(BOMComponentType.CoProduct, "-20");
		assertThatCode(() -> save(line)).doesNotThrowAnyException();
		assertThat(line.getPP_Product_BOMLine_ID()).isGreaterThan(0);
	}

	@Test
	public void component_positiveQty_isSaved()
	{
		final I_PP_Product_BOMLine line = absoluteQtyLine(BOMComponentType.Component, "20");
		assertThatCode(() -> save(line)).doesNotThrowAnyException();
		assertThat(line.getPP_Product_BOMLine_ID()).isGreaterThan(0);
	}
}
