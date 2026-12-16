/*
 * #%L
 * de.metas.cucumber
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

package de.metas.cucumber.stepdefs.pporder;

import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.billofmaterial.PP_Product_Bom_StepDef;
import de.metas.util.Check;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_M_Product;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;

import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/** Steps of the "Receive as issued" co-product issue method. */
@RequiredArgsConstructor
public class ReceiveAsIssued_StepDef
{
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);

	@NonNull private final PP_Order_StepDefData ppOrderTable;
	@NonNull private final PP_Order_BOMLine_StepDefData ppOrderBOMLineTable;
	@NonNull private final M_Product_StepDefData productTable;

	/**
	 * Updates an existing PP_Order_BOMLine through the normal save (so the save interceptors run).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>PP_Order_BOMLine_ID.Identifier</b> — (required) the order line<br>
	 *   <b>OPT.IssueMethod</b> — (optional) enum name or code<br>
	 *   <b>OPT.ComponentType</b> — (optional)<br>
	 *   <b>OPT.ErrorMessage</b> — (optional) the save must be refused; the message must contain every part, parts separated by " && "
	 */
	@And("update PP_Order_BOMLine:")
	public void update_PP_Order_BOMLine(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_PP_Order_BOMLine bomLine = row.getAsIdentifier(I_PP_Order_BOMLine.COLUMNNAME_PP_Order_BOMLine_ID).lookupNotNullIn(ppOrderBOMLineTable);

			PP_Product_Bom_StepDef.parseOptionalIssueMethod(row)
					.ifPresent(issueMethod -> bomLine.setIssueMethod(issueMethod.getCode()));
			row.getAsOptionalEnum(I_PP_Order_BOMLine.COLUMNNAME_ComponentType, BOMComponentType.class)
					.ifPresent(componentType -> bomLine.setComponentType(componentType.getCode()));

			final String expectedErrorMessage = row.getAsOptionalString("ErrorMessage").filter(Check::isNotBlank).orElse(null);
			if (expectedErrorMessage != null)
			{
				PP_Product_Bom_StepDef.assertRefusedWithMessage(expectedErrorMessage, () -> saveRecord(bomLine));
			}
			else
			{
				saveRecord(bomLine);
			}
		});
	}

	/** Looks the order line up fresh from the DB: the order lines are re-created when the order is re-pointed to another BOM version. */
	@And("^the PP_Order_BOMLine of PP_Order (.*) for product (.*) has IssueMethod (.*)$")
	public void order_bomLine_has_issueMethod(
			@NonNull final String ppOrderIdentifier,
			@NonNull final String productIdentifier,
			@NonNull final String expectedIssueMethod)
	{
		final I_PP_Order ppOrder = ppOrderTable.get(ppOrderIdentifier);
		final I_M_Product product = productTable.get(productIdentifier);

		final I_PP_Order_BOMLine bomLine = queryBL.createQueryBuilder(I_PP_Order_BOMLine.class)
				.addEqualsFilter(I_PP_Order_BOMLine.COLUMNNAME_PP_Order_ID, ppOrder.getPP_Order_ID())
				.addEqualsFilter(I_PP_Order_BOMLine.COLUMNNAME_M_Product_ID, product.getM_Product_ID())
				.create()
				.firstOnlyNotNull(I_PP_Order_BOMLine.class);

		InterfaceWrapperHelper.refresh(bomLine);
		assertThat(BOMComponentIssueMethod.ofNullableCode(bomLine.getIssueMethod()))
				.as("PP_Order_BOMLine.IssueMethod of the line for %s of %s", productIdentifier, ppOrderIdentifier)
				.isEqualTo(PP_Product_Bom_StepDef.parseIssueMethod(expectedIssueMethod));
	}
}
