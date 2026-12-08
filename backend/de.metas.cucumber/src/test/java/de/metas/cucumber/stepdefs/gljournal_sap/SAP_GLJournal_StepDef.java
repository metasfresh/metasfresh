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

package de.metas.cucumber.stepdefs.gljournal_sap;

import de.metas.acct.Account;
import de.metas.acct.GLCategoryId;
import de.metas.acct.GLCategoryRepository;
import de.metas.acct.GLCategoryType;
import de.metas.acct.accounts.TaxAccountsRepository;
import de.metas.acct.api.AccountId;
import de.metas.acct.api.AcctSchema;
import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.api.IAccountDAO;
import de.metas.acct.api.IAcctSchemaBL;
import de.metas.acct.api.impl.ElementValueId;
import de.metas.acct.gljournal_sap.PostingSign;
import de.metas.acct.gljournal_sap.SAPGLJournal;
import de.metas.acct.gljournal_sap.SAPGLJournalId;
import de.metas.acct.gljournal_sap.SAPGLJournalLine;
import de.metas.acct.gljournal_sap.SAPGLJournalLineId;
import de.metas.acct.gljournal_sap.TaxSOPOType;
import de.metas.acct.gljournal_sap.service.SAPGLJournalCopyRequest;
import de.metas.acct.gljournal_sap.service.SAPGLJournalLineCreateRequest;
import de.metas.acct.gljournal_sap.service.SAPGLJournalService;
import de.metas.acct.gljournal_sap.service.SAPGLJournalTaxProvider;
import de.metas.acct.model.I_SAP_GLJournal;
import de.metas.acct.model.I_SAP_GLJournalLine;
import de.metas.acct.model.X_SAP_GLJournal;
import de.metas.bpartner.BPartnerId;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.accounting.C_ElementValue_StepDef;
import de.metas.cucumber.stepdefs.accounting.C_ElementValue_StepDefData;
import de.metas.cucumber.stepdefs.org.AD_Org_StepDefData;
import de.metas.cucumber.stepdefs.tax.C_Tax_StepDefData;
import de.metas.currency.CurrencyCode;
import de.metas.currency.CurrencyRepository;
import de.metas.currency.ICurrencyDAO;
import de.metas.document.DocBaseType;
import de.metas.document.DocTypeId;
import de.metas.document.DocTypeQuery;
import de.metas.document.IDocTypeDAO;
import de.metas.document.dimension.Dimension;
import de.metas.document.engine.IDocument;
import de.metas.document.engine.IDocumentBL;
import de.metas.elementvalue.ElementValue;
import de.metas.elementvalue.ElementValueService;
import de.metas.money.CurrencyConversionTypeId;
import de.metas.money.CurrencyId;
import de.metas.organization.OrgId;
import de.metas.tax.api.TaxId;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.assertj.core.api.SoftAssertions;
import org.compiere.SpringContextHolder;
import org.compiere.util.TimeUtil;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * Step definitions for SAP GL journals ({@link I_SAP_GLJournal} / {@code SAP_GLJournalLine}, the "Hauptbuchjournal" window).
 *
 * <p>The header record is saved directly (document no. from the document type; the window's callouts do not run), the lines are added
 * through {@link SAPGLJournalService#createLine} (not through the window's line record save), tax lines can be generated through
 * {@link SAPGLJournalService#regenerateTaxLines} (as the "Generate tax lines" process does), and the journal is completed through the document
 * engine, which also schedules the posting ({@code Doc_SAPGLJournal}). Use {@code Wait until documents <identifier> is posted} afterwards.
 *
 * <p><b>Gherkin usage example</b>:
 * <pre>{@code
 * And metasfresh contains C_ElementValues:
 *   | Identifier    |
 *   | counterAcct   |
 * And metasfresh contains SAP_GLJournal:
 *   | Identifier | DateDoc    | DateAcct   | C_Currency_ID |
 *   | sgj        | 2024-01-10 | 2024-01-12 | EUR           |
 * And metasfresh contains SAP_GLJournalLines:
 *   | SAP_GLJournal_ID | PostingSign | Amount | Account_ID  | C_Tax_ID | SAP_DetermineTaxBase | C_BPartner_ID |
 *   | sgj              | D           | 19.00  |             | tax19p   | Y                    | vendor        |
 *   | sgj              | C           | 19.00  | counterAcct |          |                      |               |
 * And the SAP GL journal "sgj" is completed
 * And Wait until documents sgj is posted
 * }</pre>
 */
@RequiredArgsConstructor
public class SAP_GLJournal_StepDef
{
	@NonNull private final SAP_GLJournal_StepDefData glJournalTable;
	@NonNull private final SAP_GLJournalLine_StepDefData glJournalLineTable;
	@NonNull private final C_ElementValue_StepDefData elementValueTable;
	@NonNull private final C_ElementValue_StepDef elementValueStepDef;
	@NonNull private final C_Tax_StepDefData taxTable;
	@NonNull private final C_BPartner_StepDefData bpartnerTable;
	@NonNull private final AD_Org_StepDefData orgTable;

	@NonNull private final ElementValueService elementValueService = SpringContextHolder.instance.getBean(ElementValueService.class);
	@NonNull private final SAPGLJournalService glJournalService = SpringContextHolder.instance.getBean(SAPGLJournalService.class);
	@NonNull private final SAPGLJournalTaxProvider taxProvider = SpringContextHolder.instance.getBean(SAPGLJournalTaxProvider.class);
	@NonNull private final CurrencyRepository currencyRepository = SpringContextHolder.instance.getBean(CurrencyRepository.class);
	@NonNull private final GLCategoryRepository glCategoryRepository = SpringContextHolder.instance.getBean(GLCategoryRepository.class);
	@NonNull private final IAcctSchemaBL acctSchemaBL = Services.get(IAcctSchemaBL.class);
	@NonNull private final TaxAccountsRepository taxAccountsRepository = SpringContextHolder.instance.getBean(TaxAccountsRepository.class);
	@NonNull private final IAccountDAO accountDAO = Services.get(IAccountDAO.class);
	@NonNull private final ICurrencyDAO currencyDAO = Services.get(ICurrencyDAO.class);
	@NonNull private final IDocTypeDAO docTypeDAO = Services.get(IDocTypeDAO.class);
	@NonNull private final IDocumentBL documentBL = Services.get(IDocumentBL.class);

	/**
	 * Creates drafted SAP GL journal headers in the primary accounting schema of {@link StepDefConstants#CLIENT_ID}, organisation {@link StepDefConstants#ORG_ID} unless {@code AD_Org_ID} is given,
	 * with the default GL journal document type ({@code DocBaseType=GLJ}).
	 *
	 * <p><b>Columns</b>:
	 * <ul>
	 *     <li>{@code Identifier} — (required) identifier of the journal</li>
	 *     <li>{@code DateDoc} — (required) document date</li>
	 *     <li>{@code DateAcct} — (optional) accounting date; defaults to {@code DateDoc}</li>
	 *     <li>{@code C_Currency_ID} — (optional) ISO code of the journal currency; defaults to the accounting schema currency</li>
	 *     <li>{@code AD_Org_ID} — (optional) identifier of an {@code AD_Org}; defaults to {@link StepDefConstants#ORG_ID}.
	 *         Used for the journal's organisation, the document type lookup and the currency conversion type lookup</li>
	 *     <li>{@code Description} — (optional)</li>
	 * </ul>
	 */
	@Given("metasfresh contains SAP_GLJournal:")
	public void createSAPGLJournals(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::createSAPGLJournal);
	}

	private void createSAPGLJournal(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier identifier = row.getAsIdentifier();
		final AcctSchema acctSchema = acctSchemaBL.getPrimaryAcctSchema(StepDefConstants.CLIENT_ID);
		final OrgId orgId = row.getAsOptionalIdentifier("AD_Org_ID")
				.map(orgTable::getId)
				.orElse(StepDefConstants.ORG_ID);

		final Timestamp dateDoc = row.getAsLocalDateTimestamp(I_SAP_GLJournal.COLUMNNAME_DateDoc);
		final Timestamp dateAcct = row.getAsOptionalLocalDateTimestamp(I_SAP_GLJournal.COLUMNNAME_DateAcct).orElse(dateDoc);

		final CurrencyId acctCurrencyId = acctSchema.getCurrencyId();
		final CurrencyId currencyId = row.getAsOptionalString(I_SAP_GLJournal.COLUMNNAME_C_Currency_ID)
				.map(CurrencyCode::ofThreeLetterCode)
				.map(currencyRepository::getCurrencyIdByCurrencyCode)
				.orElse(acctCurrencyId);

		final DocTypeId docTypeId = docTypeDAO.getDocTypeId(DocTypeQuery.builder()
				.docBaseType(DocBaseType.GLJournal)
				.adClientId(StepDefConstants.CLIENT_ID.getRepoId())
				.adOrgId(orgId.getRepoId())
				.build());
		final GLCategoryId glCategoryId = glCategoryRepository.getDefaultId(StepDefConstants.CLIENT_ID, GLCategoryType.Manual)
				.orElseThrow(() -> new AdempiereException("No default GL_Category found for " + StepDefConstants.CLIENT_ID));
		final CurrencyConversionTypeId conversionTypeId = currencyDAO.getDefaultConversionTypeId(StepDefConstants.CLIENT_ID, orgId, TimeUtil.asInstant(dateAcct));

		final I_SAP_GLJournal record = InterfaceWrapperHelper.newInstance(I_SAP_GLJournal.class);
		record.setAD_Org_ID(orgId.getRepoId());
		record.setC_DocType_ID(docTypeId.getRepoId());
		record.setC_AcctSchema_ID(acctSchema.getId().getRepoId());
		record.setPostingType(X_SAP_GLJournal.POSTINGTYPE_Actual);
		record.setDateDoc(dateDoc);
		record.setDateAcct(dateAcct);
		record.setAcct_Currency_ID(acctCurrencyId.getRepoId());
		record.setC_Currency_ID(currencyId.getRepoId());
		record.setC_ConversionType_ID(conversionTypeId.getRepoId());
		// same currency => rate 1 (the column default); a foreign currency is converted with the conversion type's rate (CurrencyRate=0 => no fixed rate),
		// unlike the window, whose callout stores a fixed rate
		record.setCurrencyRate(CurrencyId.equals(currencyId, acctCurrencyId) ? BigDecimal.ONE : BigDecimal.ZERO);
		record.setGL_Category_ID(glCategoryId.getRepoId());
		record.setDescription(row.getAsOptionalString(I_SAP_GLJournal.COLUMNNAME_Description).orElse("cucumber SAP GL journal " + identifier.getAsString()));
		record.setDocStatus(IDocument.STATUS_Drafted);
		record.setDocAction(IDocument.ACTION_Complete);
		InterfaceWrapperHelper.saveRecord(record);

		glJournalTable.putOrReplace(identifier, record);
	}

	/**
	 * Adds lines to SAP GL journals created with {@code metasfresh contains SAP_GLJournal:}, in the given order.
	 *
	 * <p><b>Columns</b>:
	 * <ul>
	 *     <li>{@code SAP_GLJournal_ID} — (required) identifier of the journal</li>
	 *     <li>{@code PostingSign} — (required) {@code D} (debit) or {@code C} (credit)</li>
	 *     <li>{@code Amount} — (required) amount in the journal currency</li>
	 *     <li>{@code Account_ID} — (optional) identifier of a {@code C_ElementValue} (see {@code metasfresh contains C_ElementValues:});
	 *         if empty, {@code C_Tax_ID} is required and the tax account is used: the tax's {@code T_Credit_Acct} for {@code D},
	 *         its {@code T_Due_Acct} for {@code C} (the account a generated tax line gets)</li>
	 *     <li>{@code C_Tax_ID} — (optional) identifier of a {@code C_Tax}</li>
	 *     <li>{@code SAP_DetermineTaxBase} — (optional, default {@code N}) {@code Y} together with {@code C_Tax_ID} makes the line a tax line:
	 *         its {@code Fact_Acct} row gets the tax's VAT code with amount type Tax</li>
	 *     <li>{@code C_BPartner_ID} — (optional) identifier of a business partner</li>
	 *     <li>{@code Description} — (optional)</li>
	 *     <li>{@code Identifier} — (optional) identifier of the created line (registered in {@link SAP_GLJournalLine_StepDefData}); needed to refer to the line
	 *         in {@code the SAP_GLJournalLines are:} / {@code the SAP_GLJournalLines are updated:} and in the "fails with a message containing the lines" steps</li>
	 *     <li>{@code SAP_CalculateTax} — (optional, default {@code N}) {@code Y} makes the line a base line from which net and tax lines are generated
	 *         ({@code SAPGLJournalLineCreateRequest.isExplodeToNetAndTaxLines}, the "calculate tax" flag of the line)</li>
	 *     <li>{@code TaxSOPOType} — (optional) {@code S} (sales) or {@code P} (purchase), the line's VAT direction ({@code SAP_GLJournalLine.TaxSOPOType});
	 *         absent or {@code -}: not given, i.e. {@code null} (the direction is pre-filled by the service where it can be derived). Never an empty string:
	 *         the constraint {@code TaxSOPOType_Check} rejects it</li>
	 *     <li>{@code Account_AD_Org_ID} — (optional) identifier of an {@code AD_Org}; the organisation of the {@code C_ValidCombination} used for {@code Account_ID};
	 *         defaults to {@link OrgId#ANY}. A combination with another organisation has another {@code C_ValidCombination_ID} but the same {@code C_ElementValue}</li>
	 * </ul>
	 */
	@And("metasfresh contains SAP_GLJournalLines:")
	public void createSAPGLJournalLines(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::createSAPGLJournalLine);
	}

	private void createSAPGLJournalLine(@NonNull final DataTableRow row)
	{
		final I_SAP_GLJournal journalRecord = row.getAsIdentifier(I_SAP_GLJournal.COLUMNNAME_SAP_GLJournal_ID).lookupNotNullIn(glJournalTable);
		final SAPGLJournalId glJournalId = SAPGLJournalId.ofRepoId(journalRecord.getSAP_GLJournal_ID());

		final PostingSign postingSign = PostingSign.ofCode(row.getAsString("PostingSign"));
		final TaxId taxId = row.getAsOptionalIdentifier("C_Tax_ID")
				.map(taxTable::getId)
				.orElse(null);
		final BPartnerId bpartnerId = row.getAsOptionalIdentifier("C_BPartner_ID")
				.map(bpartnerTable::getId)
				.orElse(null);

		final OrgId accountOrgId = row.getAsOptionalIdentifier("Account_AD_Org_ID")
				.map(orgTable::getId)
				.orElse(OrgId.ANY);
		final TaxSOPOType taxSOPOType = extractTaxSOPOType(row);
		final boolean isExplodeToNetAndTaxLines = row.getAsOptionalBoolean("SAP_CalculateTax").orElseFalse();

		final Account account = row.getAsOptionalIdentifier("Account_ID")
				.map(elementValueIdentifier -> getAccountByElementValue(elementValueIdentifier.lookupNotNullIdIn(elementValueTable), journalRecord, accountOrgId))
				.orElseGet(() -> {
					if (taxId == null)
					{
						throw new AdempiereException("Either Account_ID or C_Tax_ID must be set: " + row);
					}
					return taxProvider.getTaxAccount(taxId, acctSchemaIdOf(journalRecord), postingSign);
				});

		final SAPGLJournalLineId lineId = glJournalService.createLine(
				SAPGLJournalLineCreateRequest.builder()
						.postingSign(postingSign)
						.account(account)
						.amount(row.getAsBigDecimal("Amount"))
						.taxId(taxId)
						.determineTaxBaseSAP(row.getAsOptionalBoolean("SAP_DetermineTaxBase").orElseFalse())
						.taxSOPOType(taxSOPOType)
						.isExplodeToNetAndTaxLines(isExplodeToNetAndTaxLines)
						.bpartnerId(bpartnerId)
						.description(row.getAsOptionalString("Description").orElse(null))
						.dimension(Dimension.EMPTY)
						.build(),
				glJournalId);

		row.getAsOptionalIdentifier()
				.ifPresent(identifier -> glJournalLineTable.putOrReplace(identifier, loadLine(lineId)));

		// the header totals were updated by the service on another instance of the record
		InterfaceWrapperHelper.refresh(journalRecord);
	}

	/**
	 * @return {@code null} if the column is absent or holds the null placeholder
	 */
	@Nullable
	private static TaxSOPOType extractTaxSOPOType(@NonNull final DataTableRow row)
	{
		return row.getAsOptionalString("TaxSOPOType")
				.map(String::trim)
				.filter(code -> !DataTableUtil.isNullPlaceholder(code))
				.map(TaxSOPOType::ofCode)
				.orElse(null);
	}

	private static I_SAP_GLJournalLine loadLine(@NonNull final SAPGLJournalLineId lineId)
	{
		final I_SAP_GLJournalLine lineRecord = InterfaceWrapperHelper.load(lineId.getRepoId(), I_SAP_GLJournalLine.class);
		InterfaceWrapperHelper.refresh(lineRecord);
		return lineRecord;
	}

	private I_SAP_GLJournal loadJournal(@NonNull final SAPGLJournalId journalId)
	{
		final I_SAP_GLJournal journalRecord = InterfaceWrapperHelper.load(journalId, I_SAP_GLJournal.class);
		InterfaceWrapperHelper.refresh(journalRecord);
		return journalRecord;
	}

	private Account getAccountByElementValue(@NonNull final ElementValueId elementValueId, @NonNull final I_SAP_GLJournal journalRecord, @NonNull final OrgId orgId)
	{
		return Account.ofId(elementValueStepDef.getOrCreateAccountId(elementValueId, acctSchemaIdOf(journalRecord), ClientId.ofRepoId(journalRecord.getAD_Client_ID()), orgId));
	}

	private static AcctSchemaId acctSchemaIdOf(@NonNull final I_SAP_GLJournal journalRecord)
	{
		return AcctSchemaId.ofRepoId(journalRecord.getC_AcctSchema_ID());
	}

	/**
	 * Generates the tax lines of the journal's base lines (lines with {@code C_Tax_ID} and without {@code SAP_DetermineTaxBase}), as the
	 * "Generate tax lines" process ({@code SAP_GLJournal_GenerateTaxLines}) does. A generated tax line gets {@code Parent_ID} = its base line
	 * and no business partner.
	 */
	@And("the tax lines of SAP GL journal {string} are generated")
	public void generateTaxLines(@NonNull final String identifier)
	{
		final I_SAP_GLJournal record = glJournalTable.get(StepDefDataIdentifier.ofString(identifier));
		glJournalService.regenerateTaxLines(SAPGLJournalId.ofRepoId(record.getSAP_GLJournal_ID()));
		// the header totals were updated by the service on another instance of the record
		InterfaceWrapperHelper.refresh(record);
	}

	/**
	 * Completes the SAP GL journal through the document engine; completion also schedules its posting.
	 */
	@And("the SAP GL journal {string} is completed")
	public void completeSAPGLJournal(@NonNull final String identifier)
	{
		final I_SAP_GLJournal record = glJournalTable.get(StepDefDataIdentifier.ofString(identifier));
		InterfaceWrapperHelper.refresh(record);
		documentBL.processEx(record, IDocument.ACTION_Complete, IDocument.STATUS_Completed);
		InterfaceWrapperHelper.refresh(record);
	}

	/**
	 * Validates SAP GL journal lines, reloaded from the database. A line is addressed by its {@code Identifier} (see
	 * {@code metasfresh contains SAP_GLJournalLines:}) or by {@code SAP_GLJournal_ID} + {@code Line}, which also finds lines generated by the system.
	 *
	 * <p><b>Columns</b>:
	 * <ul>
	 *     <li>{@code Identifier} — identifier of the line; or</li>
	 *     <li>{@code SAP_GLJournal_ID} + {@code Line} — identifier of the journal and the line number ({@code SAP_GLJournalLine.Line})</li>
	 *     <li>{@code TaxSOPOType} — (optional) expected {@code SAP_GLJournalLine.TaxSOPOType}: {@code S}, {@code P} or {@code -} (empty, i.e. {@code null})</li>
	 *     <li>{@code Account_ID} — (optional) identifier of the expected {@code C_ElementValue} of the line's {@code C_ValidCombination_ID}</li>
	 *     <li>{@code PostingSign} — (optional) {@code D} or {@code C}</li>
	 *     <li>{@code C_Tax_ID} — (optional) identifier of the expected {@code C_Tax}; {@code -} = none</li>
	 * </ul>
	 */
	@And("the SAP_GLJournalLines are:")
	public void validateSAPGLJournalLines(@NonNull final DataTable dataTable)
	{
		final SoftAssertions softly = new SoftAssertions();
		DataTableRows.of(dataTable).forEach(row -> validateSAPGLJournalLine(row, softly));
		softly.assertAll();
	}

	private void validateSAPGLJournalLine(@NonNull final DataTableRow row, @NonNull final SoftAssertions softly)
	{
		final SAPGLJournalLine line = findLine(row);
		final String description = "line " + line.getLine().toInt() + " (SAP_GLJournalLine_ID=" + line.getIdNotNull().getRepoId() + ") in " + row.toTabularString();

		if (row.getAsOptionalString("TaxSOPOType").isPresent())
		{
			softly.assertThat(line.getTaxSOPOType())
					.as("TaxSOPOType of " + description)
					.isEqualTo(extractTaxSOPOType(row));
		}

		row.getAsOptionalIdentifier("Account_ID").ifPresent(identifier -> {
			final ElementValueId expected = identifier.lookupNotNullIdIn(elementValueTable);
			softly.assertThat(getElementValueId(line))
					.as("Account_ID of " + description)
					.isEqualTo(expected);
		});

		row.getAsOptionalString("PostingSign").ifPresent(code -> softly.assertThat(line.getPostingSign())
				.as("PostingSign of " + description)
				.isEqualTo(PostingSign.ofCode(code)));

		row.getAsOptionalIdentifier("C_Tax_ID").ifPresent(identifier -> {
			final TaxId expected = identifier.isNullPlaceholder() ? null : taxTable.getId(identifier);
			softly.assertThat(line.getTaxId())
					.as("C_Tax_ID of " + description)
					.isEqualTo(expected);
		});
	}

	@NonNull
	private SAPGLJournalLine findLine(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier lineIdentifier = row.getAsOptionalIdentifier().orElse(null);
		if (lineIdentifier != null)
		{
			return getLine(glJournalLineTable.getId(lineIdentifier));
		}

		final SAPGLJournalId journalId = row.getAsIdentifier(I_SAP_GLJournal.COLUMNNAME_SAP_GLJournal_ID).lookupNotNullIdIn(glJournalTable);
		final int lineNo = row.getAsInt(I_SAP_GLJournalLine.COLUMNNAME_Line);
		return glJournalService.getById(journalId).getLines().stream()
				.filter(line -> line.getLine().toInt() == lineNo)
				.findFirst()
				.orElseThrow(() -> new AdempiereException("No SAP_GLJournalLine found for SAP_GLJournal_ID=" + journalId.getRepoId() + ", Line=" + lineNo));
	}

	@NonNull
	private SAPGLJournalLine getLine(@NonNull final SAPGLJournalLineId lineId)
	{
		return glJournalService.getById(lineId.getGlJournalId()).getLines().stream()
				.filter(line -> lineId.equals(line.getIdNotNull()))
				.findFirst()
				.orElseThrow(() -> new AdempiereException("No SAP_GLJournalLine found for " + lineId));
	}

	private ElementValueId getElementValueId(@NonNull final SAPGLJournalLine line)
	{
		return accountDAO.getElementValueIdByAccountId(line.getAccountId());
	}

	/**
	 * Changes saved SAP GL journal lines with {@link InterfaceWrapperHelper#save}, i.e. a non-UI save that runs the model interceptors
	 * (the line is loaded as a record, not changed through {@link SAPGLJournalService}).
	 *
	 * <p><b>Columns</b>:
	 * <ul>
	 *     <li>{@code Identifier} — identifier of the line; or</li>
	 *     <li>{@code SAP_GLJournal_ID} + {@code Line} — identifier of the journal and the line number ({@code SAP_GLJournalLine.Line}), to address a line generated by the system</li>
	 *     <li>{@code Account_ID} — (optional) identifier of a {@code C_ElementValue}; the line gets its combination with {@link OrgId#ANY}</li>
	 *     <li>{@code PostingSign} — (optional) {@code D} or {@code C}</li>
	 *     <li>{@code C_Tax_ID} — (optional) identifier of a {@code C_Tax}; {@code -} = none</li>
	 *     <li>{@code TaxSOPOType} — (optional) {@code S} or {@code P}; {@code -} = clear (written as {@code null}, never as an empty string)</li>
	 * </ul>
	 */
	@And("the SAP_GLJournalLines are updated:")
	public void updateSAPGLJournalLines(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::updateSAPGLJournalLine);
	}

	private void updateSAPGLJournalLine(@NonNull final DataTableRow row)
	{
		final I_SAP_GLJournalLine record = loadLine(findLine(row).getIdNotNull());

		row.getAsOptionalIdentifier("Account_ID").ifPresent(identifier -> {
			final I_SAP_GLJournal journalRecord = loadJournal(SAPGLJournalId.ofRepoId(record.getSAP_GLJournal_ID()));
			final Account account = getAccountByElementValue(identifier.lookupNotNullIdIn(elementValueTable), journalRecord, OrgId.ANY);
			record.setC_ValidCombination_ID(account.getAccountId().getRepoId());
		});
		row.getAsOptionalString("PostingSign").ifPresent(code -> record.setPostingSign(PostingSign.ofCode(code).getCode()));
		row.getAsOptionalIdentifier("C_Tax_ID").ifPresent(identifier -> {
			final TaxId taxId = identifier.isNullPlaceholder() ? null : taxTable.getId(identifier);
			record.setC_Tax_ID(TaxId.toRepoId(taxId));
		});
		if (row.getAsOptionalString("TaxSOPOType").isPresent())
		{
			record.setTaxSOPOType(TaxSOPOType.toCodeOrNull(extractTaxSOPOType(row)));
		}

		InterfaceWrapperHelper.save(record);

		row.getAsOptionalIdentifier()
				.ifPresent(lineIdentifier -> glJournalLineTable.putOrReplace(lineIdentifier, loadLine(SAPGLJournalLineId.ofRepoId(record.getSAP_GLJournal_ID(), record.getSAP_GLJournalLine_ID()))));
	}

	/**
	 * Copies a SAP GL journal as the "Copy document" process ({@code SAP_GLJournal_CopyDocument}) does, through
	 * {@link SAPGLJournalService#copy(SAPGLJournalCopyRequest)}, and registers the new journal (a draft) under the second identifier.
	 *
	 * @param identifier    identifier of the source journal
	 * @param newIdentifier identifier under which the copy is registered in {@link SAP_GLJournal_StepDefData}
	 * @param dateDoc       the copy's document date, {@code yyyy-MM-dd}
	 * @param negateAmounts {@code Y} or {@code N}
	 */
	@And("the SAP GL journal {string} is copied as {string} with DateDoc {string} and NegateAmounts {string}")
	public void copySAPGLJournal(
			@NonNull final String identifier,
			@NonNull final String newIdentifier,
			@NonNull final String dateDoc,
			@NonNull final String negateAmounts)
	{
		final I_SAP_GLJournal sourceRecord = glJournalTable.get(StepDefDataIdentifier.ofString(identifier));
		final SAPGLJournal createdJournal = glJournalService.copy(SAPGLJournalCopyRequest.builder()
				.sourceJournalId(SAPGLJournalId.ofRepoId(sourceRecord.getSAP_GLJournal_ID()))
				.dateDoc(LocalDate.parse(dateDoc).atStartOfDay(ZoneId.systemDefault()).toInstant())
				.negateAmounts(StringUtils.toBoolean(negateAmounts))
				.build());

		glJournalTable.putOrReplace(StepDefDataIdentifier.ofString(newIdentifier), loadJournal(createdJournal.getId()));
	}

	/**
	 * Completes the SAP GL journal through the document engine, expects it to fail, and checks the error text: it names every given line
	 * (its {@code SAP_GLJournalLine.Line} number and the {@code C_ElementValue.Value} of its account), and the journal stays a draft.
	 *
	 * <p><b>Columns</b>:
	 * <ul>
	 *     <li>{@code SAP_GLJournalLine} — (required) identifier of a line (see {@code metasfresh contains SAP_GLJournalLines:})</li>
	 * </ul>
	 */
	@And("completing the SAP GL journal {string} fails with a message containing the lines:")
	public void completingFailsWithLines(@NonNull final String identifier, @NonNull final DataTable dataTable)
	{
		final I_SAP_GLJournal record = glJournalTable.get(StepDefDataIdentifier.ofString(identifier));
		assertFailsWithLines(
				record,
				() -> documentBL.processEx(record, IDocument.ACTION_Complete, IDocument.STATUS_Completed),
				dataTable);
	}

	/**
	 * Same as {@code completing the SAP GL journal ... fails with a message containing the lines:}, for generating the tax lines (as the
	 * "Generate tax lines" process does); the journal stays unchanged: still a draft, with the same number of lines.
	 */
	@And("generating the tax lines of SAP GL journal {string} fails with a message containing the lines:")
	public void generatingTaxLinesFailsWithLines(@NonNull final String identifier, @NonNull final DataTable dataTable)
	{
		final I_SAP_GLJournal record = glJournalTable.get(StepDefDataIdentifier.ofString(identifier));
		final SAPGLJournalId journalId = SAPGLJournalId.ofRepoId(record.getSAP_GLJournal_ID());
		final int lineCountBefore = countLines(journalId);

		assertFailsWithLines(
				record,
				() -> glJournalService.regenerateTaxLines(journalId),
				dataTable);

		assertThat(countLines(journalId)).as("number of lines of the journal after the failed generation").isEqualTo(lineCountBefore);
	}

	private int countLines(@NonNull final SAPGLJournalId journalId)
	{
		return glJournalService.getById(journalId).getLines().size();
	}

	private void assertFailsWithLines(
			@NonNull final I_SAP_GLJournal record,
			@NonNull final Runnable action,
			@NonNull final DataTable dataTable)
	{
		final Throwable error = catchThrowable(action::run);
		assertThat(error).as("the action shall fail").isNotNull();
		final String message = error.getMessage();

		final SoftAssertions softly = new SoftAssertions();
		DataTableRows.of(dataTable).forEach(row -> {
			final SAPGLJournalLine line = getLine(glJournalLineTable.getId(row.getAsIdentifier("SAP_GLJournalLine")));
			final ElementValue elementValue = elementValueService.getById(getElementValueId(line));
			final int lineNo = line.getLine().toInt();
			softly.assertThat(message)
					.as("error message, to contain the line " + lineNo + " and its account " + elementValue.getValue())
					.contains(lineNo + " (" + elementValue.getValue() + " ");
		});
		softly.assertAll();

		InterfaceWrapperHelper.refresh(record);
		assertThat(record.getDocStatus()).as("SAP_GLJournal.DocStatus after the failure").isEqualTo(IDocument.STATUS_Drafted);
	}

	/**
	 * Asserts that the line's {@code C_ValidCombination_ID} is not the {@code C_Tax_Acct.T_Due_Acct} of the tax, although both have the same
	 * {@code C_ElementValue} ({@code Account_ID}): e.g. a line created with {@code Account_AD_Org_ID}, which a decision by {@code C_ValidCombination_ID} alone would not
	 * recognise as the tax's VAT account.
	 */
	@And("the line {string} has another C_ValidCombination_ID than the T_Due_Acct of tax {string} with the same Account_ID")
	public void assertLineHasOtherCombinationThanTaxDueAcct(@NonNull final String lineIdentifier, @NonNull final String taxIdentifier)
	{
		final SAPGLJournalLine line = getLine(glJournalLineTable.getId(StepDefDataIdentifier.ofString(lineIdentifier)));
		final TaxId taxId = taxTable.getId(StepDefDataIdentifier.ofString(taxIdentifier));
		final AcctSchemaId acctSchemaId = acctSchemaBL.getPrimaryAcctSchema(StepDefConstants.CLIENT_ID).getId();
		final AccountId dueAccountId = taxAccountsRepository.getAccounts(taxId, acctSchemaId).getT_Due_AccountId();

		assertThat(line.getAccountId())
				.as("C_ValidCombination_ID of the line " + lineIdentifier + " vs T_Due_Acct of " + taxIdentifier)
				.isNotEqualTo(dueAccountId);
		assertThat(getElementValueId(line))
				.as("C_ElementValue (Account_ID) of the line " + lineIdentifier + " vs T_Due_Acct of " + taxIdentifier)
				.isEqualTo(accountDAO.getElementValueIdByAccountId(dueAccountId));
	}
}
