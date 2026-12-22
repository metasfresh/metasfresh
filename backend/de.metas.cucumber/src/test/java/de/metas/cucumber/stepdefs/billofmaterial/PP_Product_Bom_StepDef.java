/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2021 metas GmbH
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

package de.metas.cucumber.stepdefs.billofmaterial;

import de.metas.common.util.CoalesceUtil;
import de.metas.copy_with_details.CopyRecordRequest;
import de.metas.copy_with_details.CopyRecordService;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.attribute.M_AttributeSetInstance_StepDefData;
import de.metas.cucumber.stepdefs.sequence.AD_Sequence_StepDefData;
import de.metas.document.engine.IDocument;
import de.metas.document.engine.IDocumentBL;
import de.metas.product.ProductId;
import de.metas.uom.IUOMDAO;
import de.metas.uom.UomId;
import de.metas.uom.X12DE355;
import de.metas.util.Check;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.SpringContextHolder;
import org.compiere.model.PO;
import org.compiere.util.DB;
import org.adempiere.exceptions.AdempiereException;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Product;
import org.compiere.util.TimeUtil;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.BOMType;
import org.eevolution.api.BOMUse;
import org.eevolution.api.ProductBOMId;
import org.eevolution.model.I_PP_Product_BOM;
import org.eevolution.model.I_PP_Product_BOMLine;
import org.eevolution.model.I_PP_Product_BOMVersions;
import org.eevolution.model.X_PP_Product_BOM;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static de.metas.cucumber.stepdefs.StepDefConstants.DEFAULT_ValidFrom;
import static de.metas.cucumber.stepdefs.util.SqlQueryTestUtil.queryRows;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.eevolution.model.I_PP_Product_BOMLine.COLUMNNAME_M_AttributeSetInstance_ID;

/**
 * Creates and updates bills of materials ({@code PP_Product_BOM}, {@code PP_Product_BOMVersions}, {@code PP_Product_BOMLine}) for cucumber scenarios.
 *
 * @see PP_Product_BOM_StepDefData
 * @see PP_Product_BOMVersions_StepDefData
 * @see PP_Product_BOMLine_StepDefData
 */
public class PP_Product_Bom_StepDef
{
	@NonNull private final IDocumentBL documentBL = Services.get(IDocumentBL.class);
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final CopyRecordService copyRecordService = SpringContextHolder.instance.getBean(CopyRecordService.class);

	private static final int DEFAULT_C_DOCTYPE_ID = 541027;
	/** The report function rounds Cost to 6 decimals and QtyBOM derives from unrounded percentage quantities. */
	private static final BigDecimal REPORT_TOLERANCE = new BigDecimal("0.000001");

	private final M_Product_StepDefData productTable;
	private final PP_Product_BOM_StepDefData productBOMTable;
	private final PP_Product_BOMVersions_StepDefData productBomVersionsTable;
	private final PP_Product_BOMLine_StepDefData productBOMLineTable;
	private final M_AttributeSetInstance_StepDefData attributeSetInstanceTable;
	private final AD_Sequence_StepDefData adSequenceTable;

	@NonNull private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);

	public PP_Product_Bom_StepDef(
			@NonNull final M_Product_StepDefData productTable,
			@NonNull final PP_Product_BOM_StepDefData productBOMTable,
			@NonNull final PP_Product_BOMVersions_StepDefData productBomVersionsTable,
			@NonNull final PP_Product_BOMLine_StepDefData productBOMLineTable,
			@NonNull final M_AttributeSetInstance_StepDefData attributeSetInstanceTable,
			@NonNull final AD_Sequence_StepDefData adSequenceTable
	)
	{
		this.productTable = productTable;
		this.productBOMTable = productBOMTable;
		this.productBomVersionsTable = productBomVersionsTable;
		this.productBOMLineTable = productBOMLineTable;
		this.attributeSetInstanceTable = attributeSetInstanceTable;
		this.adSequenceTable = adSequenceTable;
	}

	/**
	 * Creates (or updates the existing) PP_Product_BOM of a product.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (optional) identifier of the BOM<br>
	 *   <b>M_Product_ID</b> — (required, identifier-ref) the finished good<br>
	 *   <b>PP_Product_BOMVersions_ID</b> — (optional) identifier of the BOM versions record<br>
	 *   <b>ValidFrom</b>, <b>BOMType</b>, <b>M_AttributeSetInstance_ID</b> — (optional)
	 * @cucumber.example
	 * <pre>
	 * Given metasfresh contains PP_Product_BOM
	 *   | Identifier | M_Product_ID | PP_Product_BOMVersions_ID |
	 *   | bom        | finishedGood | bomVersions               |
	 * </pre>
	 */
	@Given("metasfresh contains PP_Product_BOM")
	public void add_PP_Product_Bom(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::createPP_Product_BOM);
	}

	/**
	 * Creates the lines of a PP_Product_BOM. A row updates the existing line of the same product in the same BOM, unless <b>IsAdditionalLine</b> is Y.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (optional) identifier of the line<br>
	 *   <b>PP_Product_BOM_ID</b> — (required, identifier-ref) the BOM<br>
	 *   <b>M_Product_ID</b> — (required, identifier-ref) the component<br>
	 *   <b>QtyBatch</b> — (required) qty per finished good (percentage if IsQtyPercentage is Y)<br>
	 *   <b>IsAdditionalLine</b> — (optional, default N) Y always adds another line, e.g. the same component twice in one BOM<br>
	 *   <b>ValidTo</b> — (optional, local date) the line is left out when a PP_Order's BOM lines are created for a later start date<br>
	 *   <b>IsAllowIssuingAnyProduct</b> — (optional, boolean) if set, overrides the line's IsAllowIssuingAnyProduct<br>
	 *   <b>ComponentType</b>, <b>ValidFrom</b>, <b>IsQtyPercentage</b>, <b>C_UOM_ID.X12DE355</b>, <b>M_AttributeSetInstance_ID</b> — (optional)
	 * @cucumber.example
	 * <pre>
	 * Given metasfresh contains PP_Product_BOMLines
	 *   | Identifier | PP_Product_BOM_ID | M_Product_ID | QtyBatch | IsAdditionalLine |
	 *   | bomLineTwo | bom               | component    | 2        | Y                |
	 * </pre>
	 */
	@Given("metasfresh contains PP_Product_BOMLines")
	public void add_PP_Product_BOMLine(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName("PP_Product_BOMLine")
				.forEach(this::createPP_Product_BOMLine);
	}

	/**
	 * Completes the PP_Product_BOM registered under the given identifier.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: PP_Product_BOM_StepDefData
	 * @cucumber.example {@code And the PP_Product_BOM identified by bom is completed}
	 */
	@And("^the PP_Product_BOM identified by (.*) is completed$")
	public void product_BOM_is_completed(@NonNull final String productBOMIdentifier)
	{
		final I_PP_Product_BOM productBOM = productBOMTable.get(productBOMIdentifier);
		productBOM.setDocAction(IDocument.ACTION_Complete);
		documentBL.processEx(productBOM, IDocument.ACTION_Complete, IDocument.STATUS_Completed);
	}

	/**
	 * Updates attributes of an existing PP_Product_BOM record (identified by its identifier alias).
	 * Currently supports setting the lot-number sequence ({@code LotNo_Sequence_ID}).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>PP_Product_BOM_ID</b> — (required, identifier-ref) BOM to update<br>
	 *   <b>LotNo_Sequence_ID</b> — (optional, identifier-ref) AD_Sequence to use for lot-number generation<br>
	 * @cucumber.depends StepDefData: PP_Product_BOM_StepDefData, AD_Sequence_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And update PP_Product_BOM:
	 *   | PP_Product_BOM_ID | LotNo_Sequence_ID |
	 *   | bom               | seq_provider      |
	 * </pre>
	 */
	@And("update PP_Product_BOM:")
	public void update_PP_Product_BOM(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_PP_Product_BOM bom = row.getAsIdentifier(I_PP_Product_BOM.COLUMNNAME_PP_Product_BOM_ID).lookupNotNullIn(productBOMTable);

			// only persist when a supported column is actually present, to avoid a no-op UPDATE on the (just-completed) document
			row.getAsOptionalIdentifier(I_PP_Product_BOM.COLUMNNAME_LotNo_Sequence_ID)
					.map(id -> id.lookupNotNullIn(adSequenceTable))
					.ifPresent(seq -> {
						bom.setLotNo_Sequence_ID(seq.getAD_Sequence_ID());
						saveRecord(bom);
					});
		});
	}

	/**
	 * Clones a PP_Product_BOM via {@link CopyRecordService}, the way the WebUI "Clone" does: the BOM lines are copied too.
	 * Each copied PP_Product_BOMLine is registered as {@code <identifier of the original line>_clone}; the copy is matched to the original by <b>Line</b>.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And the PP_Product_BOM identified by bom is cloned as bomClone
	 * </pre>
	 */
	@And("^the PP_Product_BOM identified by (.*) is cloned as (.*)$")
	public void product_BOM_is_cloned(@NonNull final String productBOMIdentifier, @NonNull final String clonedBOMIdentifier)
	{
		final I_PP_Product_BOM originalBOM = productBOMTable.get(productBOMIdentifier);

		final PO clonedPO = copyRecordService.copyRecord(CopyRecordRequest.builder()
				.tableRecordReference(TableRecordReference.of(I_PP_Product_BOM.Table_Name, originalBOM.getPP_Product_BOM_ID()))
				.build());
		final I_PP_Product_BOM clonedBOM = InterfaceWrapperHelper.load(clonedPO.get_ID(), I_PP_Product_BOM.class);
		productBOMTable.putOrReplace(clonedBOMIdentifier, clonedBOM);

		final List<I_PP_Product_BOMLine> clonedLines = queryBL.createQueryBuilder(I_PP_Product_BOMLine.class)
				.addEqualsFilter(I_PP_Product_BOMLine.COLUMNNAME_PP_Product_BOM_ID, clonedBOM.getPP_Product_BOM_ID())
				.create()
				.list();

		final Map<String, I_PP_Product_BOMLine> clonedLinesByIdentifier = new LinkedHashMap<>();
		productBOMLineTable.forEach((lineIdentifier, originalLine) -> {
			if (!ProductBOMId.equals(ProductBOMId.ofRepoId(originalLine.getPP_Product_BOM_ID()), ProductBOMId.ofRepoId(originalBOM.getPP_Product_BOM_ID())))
			{
				return;
			}
			clonedLines.stream()
					.filter(clonedLine -> clonedLine.getLine() == originalLine.getLine())
					.findFirst()
					.ifPresent(clonedLine -> clonedLinesByIdentifier.put(lineIdentifier.getAsString() + "_clone", clonedLine));
		});
		clonedLinesByIdentifier.forEach(productBOMLineTable::putOrReplace);
	}

	/**
	 * Updates an existing PP_Product_BOMLine through the normal save (so the save interceptors run).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>PP_Product_BOMLine_ID</b> — (required) the line<br>
	 *   <b>IssueMethod</b> — (optional) enum name or code, e.g. ReceiveAsIssued<br>
	 *   <b>ComponentType</b>, <b>QtyBatch</b> (QtyBatch of a percentage line, else QtyBOM), <b>Description</b> — (optional)<br>
	 *   <b>BypassInterceptors</b> — (optional, Y) test-data setup only: writes IssueMethod with plain SQL, so a line exists as if it
	 *   had been saved before a save check existed; the other columns of the row are still saved normally<br>
	 *   <b>ErrorCode</b> — (optional) the save must be refused with this AD_Message.ErrorCode (stable, unlike the translated text); <b>ErrorMessage</b> — (optional) a message containing this text
	 * @cucumber.example
	 * <pre>
	 * When update PP_Product_BOMLine:
	 *   | PP_Product_BOMLine_ID | IssueMethod          | ErrorCode                              |
	 *   | cpLine                | IssueOnlyForReceived | ISSUE_METHOD_NOT_ALLOWED_FOR_COMP_TYPE |
	 * </pre>
	 */
	@And("update PP_Product_BOMLine:")
	public void update_PP_Product_BOMLine(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_PP_Product_BOMLine bomLine = row.getAsIdentifier(I_PP_Product_BOMLine.COLUMNNAME_PP_Product_BOMLine_ID).lookupNotNullIn(productBOMLineTable);
			final BOMComponentIssueMethod issueMethod = parseOptionalIssueMethod(row).orElse(null);
			final boolean bypassInterceptors = row.getAsOptionalBoolean("BypassInterceptors").orElseFalse();

			if (bypassInterceptors)
			{
				if (issueMethod == null)
				{
					throw new AdempiereException("BypassInterceptors needs an IssueMethod");
				}
				DB.executeUpdateAndThrowExceptionOnFail(
						"UPDATE PP_Product_BOMLine SET IssueMethod=? WHERE PP_Product_BOMLine_ID=?",
						new Object[] { issueMethod.getCode(), bomLine.getPP_Product_BOMLine_ID() },
						ITrx.TRXNAME_ThreadInherited);
				InterfaceWrapperHelper.refresh(bomLine);
			}
			else
			{
				if (issueMethod != null)
				{
					bomLine.setIssueMethod(issueMethod.getCode());
				}
			}

			row.getAsOptionalEnum(I_PP_Product_BOMLine.COLUMNNAME_ComponentType, BOMComponentType.class)
					.ifPresent(componentType -> bomLine.setComponentType(componentType.getCode()));
			row.getAsOptionalBigDecimal(I_PP_Product_BOMLine.COLUMNNAME_QtyBatch)
					.ifPresent(qty -> {
						if (bomLine.isQtyPercentage())
						{
							bomLine.setQtyBatch(qty);
						}
						else
						{
							bomLine.setQtyBOM(qty);
						}
					});
			row.getAsOptionalString(I_PP_Product_BOMLine.COLUMNNAME_Description).ifPresent(bomLine::setDescription);

			if (assertRefusedIfExpected(row, () -> saveRecord(bomLine)))
			{
				// discard the refused values, so a later save of this record does not store them
				InterfaceWrapperHelper.refresh(bomLine);
			}
			else
			{
				saveRecord(bomLine);
			}
		});
	}

	/**
	 * Asserts the {@code IssueMethod} (enum name or code) of the given PP_Product_BOMLine, read fresh from the DB.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And the PP_Product_BOMLine identified by rework has IssueMethod ReceiveAsIssued
	 * </pre>
	 */
	@And("^the PP_Product_BOMLine identified by (.*) has IssueMethod (.*)$")
	public void bomLine_has_issueMethod(@NonNull final String bomLineIdentifier, @NonNull final String expectedIssueMethod)
	{
		final I_PP_Product_BOMLine bomLine = productBOMLineTable.get(bomLineIdentifier);
		InterfaceWrapperHelper.refresh(bomLine);
		assertThat(BOMComponentIssueMethod.ofNullableCode(bomLine.getIssueMethod()))
				.as("PP_Product_BOMLine.IssueMethod of %s", bomLineIdentifier)
				.isEqualTo(parseIssueMethod(expectedIssueMethod));
	}

	/** @return the issue method named in column <b>IssueMethod</b>, by enum name (e.g. ReceiveAsIssued) or code. */
	public static Optional<BOMComponentIssueMethod> parseOptionalIssueMethod(@NonNull final DataTableRow row)
	{
		return row.getAsOptionalString(I_PP_Product_BOMLine.COLUMNNAME_IssueMethod)
				.filter(Check::isNotBlank)
				.map(PP_Product_Bom_StepDef::parseIssueMethod);
	}

	public static BOMComponentIssueMethod parseIssueMethod(@NonNull final String value)
	{
		final String valueNorm = value.trim();
		for (final BOMComponentIssueMethod method : BOMComponentIssueMethod.values())
		{
			if (method.name().equals(valueNorm))
			{
				return method;
			}
		}
		return BOMComponentIssueMethod.ofCode(valueNorm);
	}

	/**
	 * Runs {@code action}, which must be refused with the {@code AD_Message.ErrorCode} of column <b>ErrorCode</b>
	 * and, when given, a message containing column <b>ErrorMessage</b> (the user-facing text).
	 *
	 * @return false (and runs nothing) when the row names neither column
	 */
	public static boolean assertRefusedIfExpected(@NonNull final DataTableRow row, @NonNull final Runnable action)
	{
		final String errorCode = row.getAsOptionalString("ErrorCode").filter(Check::isNotBlank).orElse(null);
		final String errorMessage = row.getAsOptionalString("ErrorMessage").filter(Check::isNotBlank).orElse(null);
		if (errorCode == null && errorMessage == null)
		{
			return false;
		}

		if (errorCode != null)
		{
			StepDefUtil.assertRefusedWithErrorCode(errorCode, action);
		}
		if (errorMessage != null)
		{
			StepDefUtil.assertRefusedWithMessageContaining(errorMessage, action);
		}
		return true;
	}

	private void createPP_Product_BOMLine(@NonNull final DataTableRow row)
	{
		final I_PP_Product_BOM bom = row.getAsIdentifier(I_PP_Product_BOM.COLUMNNAME_PP_Product_BOM_ID).lookupNotNullIn(productBOMTable);
		final ProductBOMId bomId = ProductBOMId.ofRepoId(bom.getPP_Product_BOM_ID());

		final I_M_Product productRecord = row.getAsIdentifier(I_M_Product.COLUMNNAME_M_Product_ID).lookupNotNullIn(productTable);

		// By default an existing line of the same product in the same BOM is updated; IsAdditionalLine=Y always adds another line (a BOM with the same component twice)
		final boolean isAdditionalLine = row.getAsOptionalBoolean("IsAdditionalLine").orElseFalse();
		final I_PP_Product_BOMLine bomLine = isAdditionalLine
				? newInstance(I_PP_Product_BOMLine.class)
				: CoalesceUtil.coalesceSuppliersNotNull(
				() -> queryBL.createQueryBuilder(I_PP_Product_BOMLine.class)
						.addEqualsFilter(I_PP_Product_BOMLine.COLUMNNAME_M_Product_ID, productRecord.getM_Product_ID())
						.addEqualsFilter(I_PP_Product_BOMLine.COLUMNNAME_PP_Product_BOM_ID, bomId)
						.create()
						.firstOnly(I_PP_Product_BOMLine.class),
				() -> newInstance(I_PP_Product_BOMLine.class));

		bomLine.setPP_Product_BOM_ID(bomId.getRepoId());
		bomLine.setM_Product_ID(productRecord.getM_Product_ID());

		final Optional<String> x12de355Code = row.getAsOptionalString(I_C_UOM.COLUMNNAME_C_UOM_ID + "." + X12DE355.class.getSimpleName());
		if (x12de355Code.isPresent())
		{
			final UomId uomId = uomDAO.getUomIdByX12DE355(X12DE355.ofCode(x12de355Code.get()));
			bomLine.setC_UOM_ID(uomId.getRepoId());
		}
		else
		{
			bomLine.setC_UOM_ID(productRecord.getC_UOM_ID());
		}

		final BOMComponentType componentType = row.getAsOptionalEnum(I_PP_Product_BOMLine.COLUMNNAME_ComponentType, BOMComponentType.class).orElse(BOMComponentType.Component);
		bomLine.setComponentType(componentType.getCode());

		final Timestamp validFrom = row.getAsOptionalLocalDate(I_PP_Product_BOMLine.COLUMNNAME_ValidFrom)
				.map(localDate -> Timestamp.valueOf(localDate.atStartOfDay()))
				.orElseGet(bom::getValidFrom);
		bomLine.setValidFrom(validFrom);

		final Boolean isAllowIssuingAnyProduct = row.getAsOptionalBoolean(I_PP_Product_BOMLine.COLUMNNAME_IsAllowIssuingAnyProduct).toBooleanOrNull();
		if (isAllowIssuingAnyProduct != null)
		{
			bomLine.setIsAllowIssuingAnyProduct(isAllowIssuingAnyProduct);
		}

		row.getAsOptionalLocalDate(I_PP_Product_BOMLine.COLUMNNAME_ValidTo)
				.map(localDate -> Timestamp.valueOf(localDate.atStartOfDay()))
				.ifPresent(bomLine::setValidTo);

		final boolean isPercentage = row.getAsOptionalBoolean(I_PP_Product_BOMLine.COLUMNNAME_IsQtyPercentage).orElseFalse();
		final BigDecimal qty = row.getAsBigDecimal(I_PP_Product_BOMLine.COLUMNNAME_QtyBatch);
		// the column is nullable with no DB/AD default; SQL functions such as PP_Product_BOM_Recursive read QtyBOM only when IsQtyPercentage = 'N', so always set the flag explicitly
		bomLine.setIsQtyPercentage(isPercentage);
		if (isPercentage)
		{
			bomLine.setQtyBatch(qty);
		}
		else
		{
			bomLine.setQtyBOM(qty);
		}

		row.getAsOptionalIdentifier(COLUMNNAME_M_AttributeSetInstance_ID)
				.map(attributeSetInstanceTable::getId)
				.ifPresent(asiId -> bomLine.setM_AttributeSetInstance_ID(asiId.getRepoId()));

		row.getAsOptionalString(I_PP_Product_BOMLine.COLUMNNAME_PickingInstruction).ifPresent(bomLine::setPickingInstruction);

		row.getAsOptionalString(I_PP_Product_BOMLine.COLUMNNAME_VariantGroup)
				.filter(Check::isNotBlank)
				.ifPresent(bomLine::setVariantGroup);
		parseOptionalIssueMethod(row).ifPresent(issueMethod -> bomLine.setIssueMethod(issueMethod.getCode()));

		if (assertRefusedIfExpected(row, () -> saveRecord(bomLine)))
		{
			return;
		}

		saveRecord(bomLine);

		row.getAsOptionalIdentifier().ifPresent(identifier -> productBOMLineTable.putOrReplace(identifier, bomLine));
	}

	private void createPP_Product_BOM(@NonNull final DataTableRow row)
	{
		final I_PP_Product_BOMVersions bomVersions = createBOMVersions(row);

		final I_M_Product productRecord = row.getAsIdentifier(I_PP_Product_BOM.COLUMNNAME_M_Product_ID).lookupNotNullIn(productTable);

		final LocalDateTime validFrom = row.getAsOptionalLocalDate(I_PP_Product_BOM.COLUMNNAME_ValidFrom).orElse(DEFAULT_ValidFrom).atStartOfDay();

		final BOMType bomType = row.getAsOptionalEnum(I_PP_Product_BOM.COLUMNNAME_BOMType, BOMType.class).orElse(BOMType.CurrentActive);

		final I_PP_Product_BOM productBOMRecord = getExistingBOM(ProductId.ofRepoId(productRecord.getM_Product_ID()), bomType)
				.orElseGet(() -> newInstance(I_PP_Product_BOM.class));

		productBOMRecord.setM_Product_ID(productRecord.getM_Product_ID());
		productBOMRecord.setC_UOM_ID(productRecord.getC_UOM_ID());
		productBOMRecord.setValue(productRecord.getValue());
		productBOMRecord.setName(productRecord.getName());
		productBOMRecord.setBOMType(bomType.getCode());
		productBOMRecord.setBOMUse(BOMUse.Manufacturing.getCode());
		productBOMRecord.setValidFrom(Timestamp.valueOf(validFrom));
		productBOMRecord.setPP_Product_BOMVersions_ID(bomVersions.getPP_Product_BOMVersions_ID());
		productBOMRecord.setC_DocType_ID(DEFAULT_C_DOCTYPE_ID);
		productBOMRecord.setDateDoc(TimeUtil.asTimestamp(Instant.now()));
		productBOMRecord.setDocStatus(X_PP_Product_BOM.DOCSTATUS_Drafted);

		row.getAsOptionalIdentifier(COLUMNNAME_M_AttributeSetInstance_ID)
				.map(attributeSetInstanceTable::getId)
				.ifPresent(asiId -> productBOMRecord.setM_AttributeSetInstance_ID(asiId.getRepoId()));

		saveRecord(productBOMRecord);

		productRecord.setIsBOM(true);
		productRecord.setIsVerified(true);
		saveRecord(productRecord);

		row.setAdditionalRowIdentifierColumnName("PP_Product_BOM");
		row.getAsOptionalIdentifier()
				.ifPresent(identifier -> productBOMTable.putOrReplace(identifier, productBOMRecord));
	}

	private Optional<I_PP_Product_BOM> getExistingBOM(@NonNull final ProductId productId, @NonNull final BOMType bomType)
	{
		final List<I_PP_Product_BOM> boms = queryBL.createQueryBuilder(I_PP_Product_BOM.class)
				.addEqualsFilter(I_PP_Product_BOM.COLUMNNAME_M_Product_ID, productId)
				.addEqualsFilter(I_PP_Product_BOM.COLUMNNAME_BOMType, bomType)
				.addOnlyActiveRecordsFilter()
				.create()
				.list();

		if (boms.isEmpty())
		{
			return Optional.empty();
		}
		else if (boms.size() == 1)
		{
			return Optional.of(boms.get(0));
		}
		else
		{
			throw new AdempiereException("More than one BOM found for " + productId + ": \n" + toString(boms));
		}
	}

	@NonNull
	private String toString(final List<I_PP_Product_BOM> boms)
	{
		if (boms.isEmpty())
		{
			return "(no BOMs)";
		}

		final StringBuilder bomInfo = new StringBuilder();
		for (final I_PP_Product_BOM bom : boms)
		{
			if (bomInfo.length() > 0)
			{
				bomInfo.append("\n");
			}
			bomInfo.append(bom);
			productBOMTable.getFirstIdentifierByRecord(bom)
					.ifPresent(identifier -> bomInfo.append(", identified by `").append(identifier).append("`"));
		}

		return bomInfo.toString();
	}

	private I_PP_Product_BOMVersions createBOMVersions(@NonNull final DataTableRow row)
	{
		final I_PP_Product_BOMVersions existingBOMVersions = row.getAsOptionalIdentifier(I_PP_Product_BOMVersions.COLUMNNAME_PP_Product_BOMVersions_ID)
				.flatMap(productBomVersionsTable::getOptional)
				.orElse(null);
		if (existingBOMVersions != null)
		{
			return existingBOMVersions;
		}

		final I_M_Product productRecord = row.getAsIdentifier(I_PP_Product_BOMVersions.COLUMNNAME_M_Product_ID).lookupNotNullIn(productTable);

		final I_PP_Product_BOMVersions bomVersionsRecord = CoalesceUtil.coalesceSuppliersNotNull(
				() -> queryBL.createQueryBuilder(I_PP_Product_BOMVersions.class)
						.addEqualsFilter(I_PP_Product_BOMVersions.COLUMNNAME_M_Product_ID, productRecord.getM_Product_ID())
						.create()
						.firstOnly(I_PP_Product_BOMVersions.class),
				() -> createNewBomVersion(productRecord));

		row.getAsOptionalIdentifier(I_PP_Product_BOMVersions.COLUMNNAME_PP_Product_BOMVersions_ID)
				.ifPresent(identifier -> productBomVersionsTable.putOrReplace(identifier, bomVersionsRecord));

		return bomVersionsRecord;
	}

	private static I_PP_Product_BOMVersions createNewBomVersion(final I_M_Product productRecord)
	{
		final I_PP_Product_BOMVersions bomVersionsRecord = newInstance(I_PP_Product_BOMVersions.class);
		bomVersionsRecord.setM_Product_ID(productRecord.getM_Product_ID());
		bomVersionsRecord.setName(productRecord.getName());

		saveRecord(bomVersionsRecord);
		return bomVersionsRecord;
	}

	/**
	 * Calls {@code PP_Product_BOM_Recursive(<bom>, NULL)} and compares its rows, in the order of the function's {@code path}, with the table.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Line</b> — (required) tree position, e.g. "1.2."<br>
	 *   <b>cumulative_qty</b> — (required) expected quantity of the node per one unit of the top BOM product<br>
	 * @cucumber.depends StepDefData: PP_Product_BOM_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then the BOM recursive explosion of bom_1 returns:
	 *   | Line | cumulative_qty |
	 *   | 1.   | 1              |
	 *   | 1.1. | 2              |
	 * </pre>
	 */
	@Then("the BOM recursive explosion of {word} returns:")
	public void the_BOM_recursive_explosion_returns(@NonNull final String bomIdentifier, @NonNull final DataTable dataTable)
	{
		final int bomId = productBOMTable.getId(bomIdentifier).getRepoId();
		final List<String> actualLines = new ArrayList<>();
		final List<BigDecimal> actualCumulativeQtys = new ArrayList<>();
		queryRows("SELECT Line, cumulative_qty FROM PP_Product_BOM_Recursive(" + bomId + "::numeric, NULL::varchar) ORDER BY path",
				rs -> {
					actualLines.add(rs.getString(1));
					actualCumulativeQtys.add(rs.getBigDecimal(2));
				});

		final List<String> expectedLines = new ArrayList<>();
		final List<BigDecimal> expectedCumulativeQtys = new ArrayList<>();
		DataTableRows.of(dataTable).forEach(row -> {
			expectedLines.add(row.getAsString("Line"));
			expectedCumulativeQtys.add(row.getAsBigDecimal("cumulative_qty"));
		});

		assertThat(actualLines).as("Line of PP_Product_BOM_Recursive rows of " + bomIdentifier).containsExactlyElementsOf(expectedLines);
		for (int i = 0; i < expectedLines.size(); i++)
		{
			assertThat(actualCumulativeQtys.get(i)).as("cumulative_qty of line " + expectedLines.get(i)).isEqualByComparingTo(expectedCumulativeQtys.get(i));
		}
	}

	/**
	 * Calls {@code PP_Product_BOM_Recursive_Report(<bom>, <today>)} and compares its rows (ordered as returned) with the table.
	 * An empty cell means "not asserted"; QtyBOM and Cost match within 0.000001.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Line</b> — (required) tree position, e.g. "1.2."<br>
	 *   <b>QtyBOM</b> — (optional) expected quantity<br>
	 *   <b>Cost</b> — (optional) expected cost<br>
	 * @cucumber.depends StepDefData: PP_Product_BOM_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then the BOM recursive report of bom_1 returns:
	 *   | Line | QtyBOM | Cost |
	 *   | 1.   | 1      |      |
	 *   | 1.1. | 2      | 10   |
	 * </pre>
	 */
	@Then("the BOM recursive report of {word} returns:")
	public void the_BOM_recursive_report_returns(@NonNull final String bomIdentifier, @NonNull final DataTable dataTable)
	{
		final int bomId = productBOMTable.getId(bomIdentifier).getRepoId();
		final List<String> actualLines = new ArrayList<>();
		final List<BigDecimal> actualQtyBOMs = new ArrayList<>();
		final List<BigDecimal> actualCosts = new ArrayList<>();
		queryRows("SELECT Line, QtyBOM, Cost FROM PP_Product_BOM_Recursive_Report(" + bomId + "::numeric, now()::date)",
				rs -> {
					actualLines.add(rs.getString(1));
					actualQtyBOMs.add(rs.getBigDecimal(2));
					actualCosts.add(rs.getBigDecimal(3));
				});

		final List<DataTableRow> expectedRows = DataTableRows.of(dataTable).toList();

		assertThat(actualLines).as("Line of PP_Product_BOM_Recursive_Report rows of " + bomIdentifier)
				.containsExactlyElementsOf(expectedRows.stream().map(row -> row.getAsString("Line")).collect(Collectors.toList()));
		for (int i = 0; i < expectedRows.size(); i++)
		{
			final int index = i;
			final String line = actualLines.get(i);
			expectedRows.get(i).getAsOptionalBigDecimal("QtyBOM")
					.ifPresent(expected -> assertThat(actualQtyBOMs.get(index)).as("QtyBOM of line " + line).isCloseTo(expected, within(REPORT_TOLERANCE)));
			expectedRows.get(i).getAsOptionalBigDecimal("Cost")
					.ifPresent(expected -> assertThat(actualCosts.get(index)).as("Cost of line " + line).isCloseTo(expected, within(REPORT_TOLERANCE)));
		}
	}
}
