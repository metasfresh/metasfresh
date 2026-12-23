package org.eevolution.model.validator;

import de.metas.business.BusinessTestHelper;
import de.metas.material.planning.pporder.LiberoException;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Product;
import org.eevolution.api.BOMComponentType;
import org.eevolution.model.I_PP_Product_BOM;
import org.eevolution.model.I_PP_Product_BOMLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.math.BigDecimal;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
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
 * zero and positive quantities are refused with the message {@link PP_Product_BOMLine#MSG_CoProductQtyMustBeNegative}.
 * <p>
 * Rework co-product lines are tested in kg, once with an absolute quantity ({@code IsQtyPercentage}=N, {@code QtyBOM})
 * and once with a percentage ({@code IsQtyPercentage}=Y, {@code QtyBatch}).
 * <p>
 * Also tests a change of {@code PP_Product_BOMLine.VariantGroup}: of a main line (effect on its variant lines)
 * and of a variant line (callout, then save).
 */
public class PP_Product_BOMLineTest
{
	private static final String MSG_KEY = PP_Product_BOMLine.MSG_CoProductQtyMustBeNegative.toAD_Message();

	private I_C_UOM kg;
	private I_PP_Product_BOM bom;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();

		POJOLookupMap.get().addModelValidator(new PP_Product_BOMLine());

		kg = BusinessTestHelper.createUOM("kg", 3, 0);
		final I_M_Product product = BusinessTestHelper.createProduct("Finished good", kg);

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

	private I_PP_Product_BOMLine savedLine(final BOMComponentType componentType, @Nullable final String variantGroup)
	{
		final I_PP_Product_BOMLine line = absoluteQtyLine(componentType, "1");
		line.setVariantGroup(variantGroup);
		save(line);
		return line;
	}

	private void assertRefusedWithMessage(final I_PP_Product_BOMLine line)
	{
		assertThatThrownBy(() -> save(line))
				.isInstanceOf(LiberoException.class)
				.extracting(e -> ((AdempiereException)e).getErrorCode())
				.isEqualTo(MSG_KEY);
	}

	@Nested
	class CoProductAbsoluteQty
	{
		@Test
		void positive_isRefused()
		{
			assertRefusedWithMessage(absoluteQtyLine(BOMComponentType.CoProduct, "20"));
		}

		@Test
		void zero_isRefused()
		{
			assertRefusedWithMessage(absoluteQtyLine(BOMComponentType.CoProduct, "0"));
		}

		@Test
		void negative_isSaved()
		{
			final I_PP_Product_BOMLine line = absoluteQtyLine(BOMComponentType.CoProduct, "-20");
			assertThatCode(() -> save(line)).doesNotThrowAnyException();
			assertThat(line.getPP_Product_BOMLine_ID()).isGreaterThan(0);
		}
	}

	@Nested
	class CoProductPercentQty
	{
		@Test
		void positive_isRefused()
		{
			assertRefusedWithMessage(percentQtyLine(BOMComponentType.CoProduct, "20"));
		}

		@Test
		void zero_isRefused()
		{
			assertRefusedWithMessage(percentQtyLine(BOMComponentType.CoProduct, "0"));
		}

		@Test
		void negative_isSaved()
		{
			final I_PP_Product_BOMLine line = percentQtyLine(BOMComponentType.CoProduct, "-20");
			assertThatCode(() -> save(line)).doesNotThrowAnyException();
			assertThat(line.getPP_Product_BOMLine_ID()).isGreaterThan(0);
		}
	}

	/**
	 * The main line of a variant group is a component or a packing line.
	 */
	@Nested
	class VariantGroupOfMainLineChanged
	{
		private void changeVariantGroup(final I_PP_Product_BOMLine line, @Nullable final String variantGroup)
		{
			line.setVariantGroup(variantGroup);
			save(line);
		}

		private void assertVariantGroup(final I_PP_Product_BOMLine line, final String expectedVariantGroup)
		{
			refresh(line);
			assertThat(line.getVariantGroup()).isEqualTo(expectedVariantGroup);
		}

		@Test
		void componentLineGetsGroup_variantOfPackingLineKeepsItsGroup()
		{
			final I_PP_Product_BOMLine component = savedLine(BOMComponentType.Component, null);
			savedLine(BOMComponentType.Packing, "02");
			final I_PP_Product_BOMLine variant = savedLine(BOMComponentType.Variant, "02");

			changeVariantGroup(component, "01");

			assertVariantGroup(variant, "02");
		}

		@Test
		void componentLineLosesGroup_variantOfPackingLineKeepsItsGroup()
		{
			final I_PP_Product_BOMLine component = savedLine(BOMComponentType.Component, "01");
			savedLine(BOMComponentType.Packing, "02");
			final I_PP_Product_BOMLine variant = savedLine(BOMComponentType.Variant, "02");

			changeVariantGroup(component, null);

			assertVariantGroup(variant, "02");
		}

		@Test
		void componentLineChangesGroup_itsVariantFollows()
		{
			final I_PP_Product_BOMLine component = savedLine(BOMComponentType.Component, "01");
			final I_PP_Product_BOMLine variant = savedLine(BOMComponentType.Variant, "01");

			changeVariantGroup(component, "03");

			assertVariantGroup(variant, "03");
		}

		@Test
		void componentLineChangesGroup_variantOfTheOtherGroupKeepsItsGroup()
		{
			final I_PP_Product_BOMLine component = savedLine(BOMComponentType.Component, "01");
			final I_PP_Product_BOMLine variant = savedLine(BOMComponentType.Variant, "01");
			savedLine(BOMComponentType.Component, "02");
			final I_PP_Product_BOMLine otherVariant = savedLine(BOMComponentType.Variant, "02");

			changeVariantGroup(component, "03");

			assertVariantGroup(variant, "03");
			assertVariantGroup(otherVariant, "02");
		}

		@Test
		void componentLineLosesGroup_withVariant_isRefused()
		{
			final I_PP_Product_BOMLine component = savedLine(BOMComponentType.Component, "01");
			savedLine(BOMComponentType.Variant, "01");

			assertThatThrownBy(() -> changeVariantGroup(component, null))
					.isInstanceOf(LiberoException.class)
					.hasMessageContaining("MandatoryVariant");
		}

		@Test
		void componentLineChangesSharedGroup_variantStaysWithPackingLine()
		{
			final I_PP_Product_BOMLine component = savedLine(BOMComponentType.Component, "01");
			savedLine(BOMComponentType.Packing, "01");
			final I_PP_Product_BOMLine variant = savedLine(BOMComponentType.Variant, "01");

			changeVariantGroup(component, "03");

			assertVariantGroup(variant, "01");
		}

		@Test
		void packingLineChangesGroup_itsVariantFollows()
		{
			final I_PP_Product_BOMLine packing = savedLine(BOMComponentType.Packing, "02");
			final I_PP_Product_BOMLine variant = savedLine(BOMComponentType.Variant, "02");

			changeVariantGroup(packing, "03");

			assertVariantGroup(variant, "03");
		}

		@Test
		void packingLineLosesGroup_withVariant_isRefused()
		{
			final I_PP_Product_BOMLine packing = savedLine(BOMComponentType.Packing, "02");
			savedLine(BOMComponentType.Variant, "02");

			assertThatThrownBy(() -> changeVariantGroup(packing, null))
					.isInstanceOf(LiberoException.class)
					.hasMessageContaining("MandatoryVariant");
		}

		@Test
		void packingLineLosesSharedGroup_variantStaysWithComponentLine()
		{
			savedLine(BOMComponentType.Component, "01");
			final I_PP_Product_BOMLine packing = savedLine(BOMComponentType.Packing, "01");
			final I_PP_Product_BOMLine variant = savedLine(BOMComponentType.Variant, "01");

			changeVariantGroup(packing, null);

			assertVariantGroup(variant, "01");
		}
	}

	/**
	 * What emptying the variant group of a variant line in the window does: first the callout, then the save.
	 */
	@Test
	void variantLineLosesGroup_calloutPasses_saveIsRefused()
	{
		savedLine(BOMComponentType.Component, "01");
		final I_PP_Product_BOMLine variant = savedLine(BOMComponentType.Variant, "01");

		variant.setVariantGroup(null);

		assertThatCode(() -> new org.eevolution.callout.PP_Product_BOMLine().validateVariantGroup(variant))
				.doesNotThrowAnyException();
		assertThatThrownBy(() -> save(variant))
				.isInstanceOf(LiberoException.class)
				.hasMessageContaining("MandatoryVariant");
	}

	@Test
	public void component_positiveQty_isSaved()
	{
		final I_PP_Product_BOMLine line = absoluteQtyLine(BOMComponentType.Component, "20");
		assertThatCode(() -> save(line)).doesNotThrowAnyException();
		assertThat(line.getPP_Product_BOMLine_ID()).isGreaterThan(0);
	}
}
