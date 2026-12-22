package de.metas.cucumber.stepdefs.accounting;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableSet;
import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.api.FactAcctQuery;
import de.metas.acct.api.IAcctSchemaDAO;
import de.metas.acct.api.IFactAcctDAO;
import de.metas.acct.vatcode.VATCodeAmountType;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.acctschema.C_AcctSchema_StepDefData;
import de.metas.cucumber.stepdefs.tax.C_Tax_StepDefData;
import de.metas.cucumber.stepdefs.tax.C_VAT_Code_StepDefData;
import de.metas.cucumber.stepdefs.M_Locator_StepDefData;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.invoice.C_Invoice_StepDefData;
import de.metas.cucumber.stepdefs.pporder.PP_Order_StepDefData;
import de.metas.cucumber.stepdefs.util.IdentifiersResolver;
import de.metas.money.MoneyService;
import de.metas.organization.IOrgDAO;
import de.metas.organization.InstantAndOrgId;
import de.metas.organization.OrgId;
import de.metas.product.ProductId;
import de.metas.tax.api.ITaxDAO;
import de.metas.uom.IUOMDAO;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import lombok.NonNull;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.adempiere.util.lang.impl.TableRecordReferenceSet;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.compiere.SpringContextHolder;
import org.compiere.acct.PostingStatus;
import org.compiere.model.I_Fact_Acct;
import org.compiere.util.DB;
import org.adempiere.ad.trx.api.ITrx;
import org.eevolution.api.IPPCostCollectorBL;
import org.eevolution.api.PPOrderId;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static de.metas.cucumber.stepdefs.accounting.AccountingCucumberHelper.newFactAcctBalanceValidator;
import static de.metas.cucumber.stepdefs.accounting.AccountingCucumberHelper.newFactAcctValidator;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Step definitions for the accounting facts ({@code Fact_Acct}): waiting for a document to be posted, asserting the booked
 * accounts and amounts, and asserting that documents are (not) posted.
 *
 * <p><b>Gherkin usage example</b>:
 * <pre>{@code
 * And Wait until documents invoice is posted
 * And the documents invoice are unposted
 * And the documents invoice are not posted
 * }</pre>
 */
public class Fact_Acct_StepDef
{
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final IAcctSchemaDAO acctSchemaDAO = Services.get(IAcctSchemaDAO.class);
	@NonNull private final IdentifiersResolver identifiersResolver;
	@NonNull private final FactAcctMatchersFactory factAcctMatchersFactory;
	@NonNull private final FactAcctToTabularStringConverter factAcctTabularStringConverter;
	@NonNull private final PP_Order_StepDefData ppOrderTable;
	@NonNull private final IFactAcctDAO factAcctDAO = Services.get(IFactAcctDAO.class);
	@NonNull private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final IPPCostCollectorBL costCollectorBL = Services.get(IPPCostCollectorBL.class);
	@NonNull private final M_Product_StepDefData productTable;
	@NonNull private final C_AcctSchema_StepDefData acctSchemaTable;
	@NonNull private final PostingQueueChecks postingQueueChecks;

	public Fact_Acct_StepDef(
			@NonNull final IdentifiersResolver identifiersResolver,
			@NonNull final C_BPartner_StepDefData bpartnerTable,
			@NonNull final C_Tax_StepDefData taxTable,
			@NonNull final C_VAT_Code_StepDefData vatCodeTable,
			@NonNull final M_Product_StepDefData productTable,
			@NonNull final M_Locator_StepDefData locatorTable,
			@NonNull final C_Invoice_StepDefData invoiceTable,
			@NonNull final C_ElementValue_StepDefData elementValueTable,
			@NonNull final PP_Order_StepDefData ppOrderTable,
			@NonNull final C_AcctSchema_StepDefData acctSchemaTable,
			@NonNull final PostingQueueChecks postingQueueChecks
	)
	{
		this.identifiersResolver = identifiersResolver;
		this.ppOrderTable = ppOrderTable;
		this.productTable = productTable;
		this.acctSchemaTable = acctSchemaTable;
		this.postingQueueChecks = postingQueueChecks;

		@NonNull final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
		@NonNull final ITaxDAO taxDAO = Services.get(ITaxDAO.class);
		@NonNull final MoneyService moneyService = SpringContextHolder.instance.getBean(MoneyService.class);
		this.factAcctMatchersFactory = FactAcctMatchersFactory.builder()
				.uomDAO(uomDAO)
				.taxDAO(taxDAO)
				.moneyService(moneyService)
				.identifiersResolver(identifiersResolver)
				.bpartnerTable(bpartnerTable)
				.taxTable(taxTable)
				.vatCodeTable(vatCodeTable)
				.productTable(productTable)
				.locatorTable(locatorTable)
				.invoiceTable(invoiceTable)
				.elementValueTable(elementValueTable)
				.acctSchemaTable(acctSchemaTable)
				.build();
		this.factAcctTabularStringConverter = FactAcctToTabularStringConverter.builder()
				.uomDAO(uomDAO)
				.taxDAO(taxDAO)
				.moneyService(moneyService)
				.bpartnerTable(bpartnerTable)
				.taxTable(taxTable)
				.productTable(productTable)
				.identifiersResolver(identifiersResolver)
				.build();
	}

	@And("^Wait until documents (.*) (is|are) posted$")
	public void waitUntilPosted(
			@NonNull final String commaSeparatedIdentifiers,
			@SuppressWarnings("unused") final String isOrAre) throws InterruptedException
	{
		final ImmutableSet<TableRecordReference> recordRefs = identifiersResolver.getTableRecordReferencesOfCommaSeparatedIdentifiers(commaSeparatedIdentifiers);
		AccountingCucumberHelper.waitUtilPosted(recordRefs);
	}

	/**
	 * Posts the given documents again (forced), as the "Repost" action does; then waits until they are posted.
	 */
	@And("^the documents (.*) are reposted$")
	public void repost(@NonNull final String commaSeparatedIdentifiers) throws InterruptedException
	{
		final ImmutableSet<TableRecordReference> recordRefs = identifiersResolver.getTableRecordReferencesOfCommaSeparatedIdentifiers(commaSeparatedIdentifiers);
		AccountingCucumberHelper.repost(TableRecordReferenceSet.of(recordRefs));
		AccountingCucumberHelper.waitUtilPosted(recordRefs);
	}

	/**
	 * Unposts the given documents the way production does: calls {@code de_metas_acct.fact_acct_unpost}, which deletes their
	 * {@code Fact_Acct} records, sets {@code Posted='N'} and queues them in {@code de_metas_acct.accounting_docs_to_repost};
	 * then waits until the accounting server has reposted them from that queue (no second repost is triggered).
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * When the documents revaluation are unposted
	 * </pre>
	 */
	@And("^the documents (.*) are unposted$")
	public void unpost(@NonNull final String commaSeparatedIdentifiers) throws InterruptedException
	{
		final ImmutableSet<TableRecordReference> recordRefs = identifiersResolver.getTableRecordReferencesOfCommaSeparatedIdentifiers(commaSeparatedIdentifiers);
		for (final TableRecordReference recordRef : recordRefs)
		{
			DB.getSQLValueStringEx(ITrx.TRXNAME_None,
					"SELECT \"de_metas_acct\".fact_acct_unpost(?, ?)",
					recordRef.getTableName(),
					recordRef.getRecord_ID());
		}
		AccountingCucumberHelper.waitUtilPosted(recordRefs);
	}

	/**
	 * Waits until the posting of each given document has finished with a posting error (i.e. {@code Posted} is neither
	 * pending nor {@code Y}); fails right away if a document gets posted. Assert the error itself afterwards, e.g. via
	 * {@code validate payments}.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * Then Wait until documents withdrawal fails to post
	 * </pre>
	 */
	@And("^Wait until documents (.*) (fails|fail) to post$")
	public void waitUntilPostingFailed(
			@NonNull final String commaSeparatedIdentifiers,
			@SuppressWarnings("unused") final String failsOrFail) throws InterruptedException
	{
		final ImmutableSet<TableRecordReference> recordRefs = identifiersResolver.getTableRecordReferencesOfCommaSeparatedIdentifiers(commaSeparatedIdentifiers);
		for (final TableRecordReference recordRef : recordRefs)
		{
			AccountingCucumberHelper.waitUntilPostingFailed(recordRef);
		}
	}

	/**
	 * Asserts the balance (debit minus credit) of the product's {@code P_Asset_Acct} fact lines up to and including {@code DateAcct},
	 * over all documents and all locators, including the fact lines without a locator (e.g. a cost revaluation's, which the
	 * inventory valuation report's warehouse rows do not contain). No fact lines means balance 0.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>M_Product_ID</b> — (required, identifier-ref)<br>
	 *   <b>DateAcct</b> — (required) the last posting date included<br>
	 *   <b>Balance</b> — (required) expected balance in the schema's currency<br>
	 *   <b>C_AcctSchema_ID</b> — (optional, identifier-ref) default: the client's primary accounting schema<br>
	 * @cucumber.example
	 * <pre>
	 * And expect P_Asset balance for product
	 *   | M_Product_ID | DateAcct   | Balance |
	 *   | product      | 2024-03-06 | 1500    |
	 * </pre>
	 */
	@And("^expect P_Asset balance for product$")
	public void assertProductAssetBalance(@NonNull final DataTable table)
	{
		DataTableRows.of(table).forEach(row -> {
			final ProductId productId = row.getAsIdentifier(I_Fact_Acct.COLUMNNAME_M_Product_ID).lookupIdIn(productTable);
			final AcctSchemaId acctSchemaId = row.getAsOptionalIdentifier(I_Fact_Acct.COLUMNNAME_C_AcctSchema_ID)
					.map(acctSchemaTable::getId)
					.orElseGet(() -> acctSchemaDAO.getPrimaryAcctSchemaId(StepDefConstants.CLIENT_ID));
			final LocalDate dateAcct = row.getAsLocalDate(I_Fact_Acct.COLUMNNAME_DateAcct);
			final BigDecimal expectedBalance = row.getAsBigDecimal("Balance");

			final BigDecimal actualBalance = AccountingCucumberHelper.getProductAssetBalance(productId, acctSchemaId, dateAcct);
			assertThat(actualBalance)
					.as("P_Asset_Acct balance of %s up to %s", row.getAsString(I_Fact_Acct.COLUMNNAME_M_Product_ID), dateAcct)
					.isEqualByComparingTo(expectedBalance);
		});
	}

	/**
	 * Makes the documents' Net postings look like postings made before Fact_Acct.VATCodeAmountType existed: the VAT code stays, the amount type is empty
	 * (the one-shot backfill leaves such rows empty when it cannot derive the type).
	 */
	@And("^the Net VAT code amount type is removed from the Fact_Acct records of documents (.*), as on postings made before the amount type existed$")
	public void removeNetVATCodeAmountType(@NonNull final String commaSeparatedIdentifiers)
	{
		for (final TableRecordReference recordRef : identifiersResolver.getTableRecordReferencesOfCommaSeparatedIdentifiers(commaSeparatedIdentifiers))
		{
			final int updated = queryBL.createQueryBuilder(I_Fact_Acct.class)
					.addEqualsFilter(I_Fact_Acct.COLUMNNAME_AD_Table_ID, recordRef.getAD_Table_ID())
					.addEqualsFilter(I_Fact_Acct.COLUMNNAME_Record_ID, recordRef.getRecord_ID())
					.addEqualsFilter(I_Fact_Acct.COLUMNNAME_VATCodeAmountType, VATCodeAmountType.Net)
					.create()
					.updateDirectly()
					.addSetColumnValue(I_Fact_Acct.COLUMNNAME_VATCodeAmountType, null)
					.execute();
			assertThat(updated).as("Net Fact_Acct records of %s", recordRef).isPositive();
		}
	}

	/**
	 * Matching philosophy:
	 * not all fact_acct-records are checked, but instead, only fact accounts that match the record-ids are fetched and then matched against the given {@code table}.
	 * Therefore, for table-rows with star: it's still important to set the {@code Record_ID}.
	 */
	@And("^Fact_Acct records are matching$")
	public void validateFullyMatchingAndPartialMatchingFactAccts(
			@NonNull final DataTable table) throws Throwable
	{
		newFactAcctValidator()
				.factAcctTabularStringConverter(factAcctTabularStringConverter)
				.matchers(factAcctMatchersFactory.createLineMatchers(table))
				.validate();
	}

	@And("^no Fact_Acct records are found for documents (.*)$")
	public void assertNoFactAccts(@NonNull final String commaSeparatedIdentifiers) throws Throwable
	{
		final ImmutableSet<TableRecordReference> recordRefs = identifiersResolver.getTableRecordReferencesOfCommaSeparatedIdentifiers(commaSeparatedIdentifiers);
		AccountingCucumberHelper.waitUtilPosted(recordRefs);
		
		newFactAcctValidator()
				.factAcctTabularStringConverter(factAcctTabularStringConverter)
				.matchers(FactAcctMatchers.noRecords(recordRefs))
				.validate();
	}

	/**
	 * Posts the given documents again (forced), as the "Repost" action does, and expects each posting to fail with the given posting status.
	 *
	 * @cucumber.example
	 * <pre>
	 * When reposting the documents revaluation fails with posting status p
	 * </pre>
	 */
	@And("^reposting the documents (.*) fails with posting status (.*)$")
	public void repostExpectingPostingError(
			@NonNull final String commaSeparatedIdentifiers,
			@NonNull final String expectedPostingStatusCode) throws InterruptedException
	{
		final PostingStatus expectedPostingStatus = PostingStatus.ofCode(expectedPostingStatusCode);
		final ImmutableSet<TableRecordReference> recordRefs = identifiersResolver.getTableRecordReferencesOfCommaSeparatedIdentifiers(commaSeparatedIdentifiers);
		try
		{
			AccountingCucumberHelper.repost(TableRecordReferenceSet.of(recordRefs));
		}
		catch (final AdempiereException ignored)
		{
			// expected: a document that is posted immediately throws its posting error; its posting status is asserted below
		}

		for (final TableRecordReference recordRef : recordRefs)
		{
			assertThat(AccountingCucumberHelper.waitUntilPostingDone(recordRef)).as("posting status of %s", recordRef).isEqualTo(expectedPostingStatus);
		}
	}

	/**
	 * Unlike {@code no Fact_Acct records are found for documents}, does not wait for the documents to be posted, so it also checks a document whose posting failed.
	 *
	 * @cucumber.example
	 * <pre>
	 * Then no Fact_Acct records exist for documents revaluation
	 * </pre>
	 */
	@And("^no Fact_Acct records exist for documents (.*)$")
	public void assertNoFactAcctsWithoutWaiting(@NonNull final String commaSeparatedIdentifiers)
	{
		final ImmutableSet<TableRecordReference> recordRefs = identifiersResolver.getTableRecordReferencesOfCommaSeparatedIdentifiers(commaSeparatedIdentifiers);
		for (final TableRecordReference recordRef : recordRefs)
		{
			final int count = queryBL.createQueryBuilder(I_Fact_Acct.class)
					.addEqualsFilter(I_Fact_Acct.COLUMNNAME_AD_Table_ID, recordRef.getAD_Table_ID())
					.addEqualsFilter(I_Fact_Acct.COLUMNNAME_Record_ID, recordRef.getRecord_ID())
					.create()
					.count();
			assertThat(count).as("Fact_Acct count of %s", recordRef).isZero();
		}
	}

	/**
	 * Does not wait: the posting status is read right away, so it also checks a document that stays unposted. Combine with {@code no Fact_Acct records exist for documents}.
	 *
	 * @cucumber.example
	 * <pre>
	 * Then the documents invoice are not posted
	 * </pre>
	 */
	@And("^the documents (.*) (?:is|are) not posted$")
	public void assertNotPosted(@NonNull final String commaSeparatedIdentifiers)
	{
		for (final TableRecordReference recordRef : identifiersResolver.getTableRecordReferencesOfCommaSeparatedIdentifiers(commaSeparatedIdentifiers))
		{
			assertThat(AccountingCucumberHelper.retrievePostingStatus(recordRef).isNotPosted()).as("%s is not posted", recordRef).isTrue();
		}
	}

	/**
	 * Remembers the number of posting requests ({@code Document_Acct_Log}) and notes ({@code AD_Note}) of each document,
	 * for {@code documents ... got no new posting request and no note}.
	 *
	 * @cucumber.example
	 * <pre>
	 * And the posting requests of documents invoice,invoiceReversal are remembered
	 * </pre>
	 */
	@And("^the posting requests of documents (.*) are remembered$")
	public void rememberPostingRequests(@NonNull final String commaSeparatedIdentifiers)
	{
		identifiersResolver.getTableRecordReferencesOfCommaSeparatedIdentifiers(commaSeparatedIdentifiers).forEach(postingQueueChecks::remember);
	}

	/**
	 * Waits until the counts are stable (posting is asynchronous), then asserts that no posting request and no note was created since {@code the posting requests of documents ... are remembered}.
	 *
	 * @cucumber.example
	 * <pre>
	 * Then documents invoice,invoiceReversal got no new posting request and no note
	 * </pre>
	 */
	@And("^documents (.*) got no new posting request and no note$")
	public void assertNoNewPostingRequest(@NonNull final String commaSeparatedIdentifiers) throws InterruptedException
	{
		for (final TableRecordReference recordRef : identifiersResolver.getTableRecordReferencesOfCommaSeparatedIdentifiers(commaSeparatedIdentifiers))
		{
			postingQueueChecks.assertNothingNewSinceRemembered(recordRef);
		}
	}

	/**
	 * Asserts that at least one new posting request ({@code Document_Acct_Log}) was created for each document since {@code the posting requests of documents ... are remembered}.
	 *
	 * @cucumber.example
	 * <pre>
	 * Then documents invoice,invoiceReversal got a new posting request
	 * </pre>
	 */
	@And("^documents (.*) got a new posting request$")
	public void assertNewPostingRequest(@NonNull final String commaSeparatedIdentifiers) throws InterruptedException
	{
		for (final TableRecordReference recordRef : identifiersResolver.getTableRecordReferencesOfCommaSeparatedIdentifiers(commaSeparatedIdentifiers))
		{
			postingQueueChecks.assertNewPostingRequestSinceRemembered(recordRef);
		}
	}

	/**
	 * Asserts that each given document has postings and that all of its {@code Fact_Acct} rows are dated ({@code DateAcct}, in the time zone of the record's organisation)
	 * on or before the given date. Waits until the documents are posted.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And all Fact_Acct records of documents importedDraft are dated on or before 2025-12-31
	 * </pre>
	 */
	@And("^all Fact_Acct records of documents (.*) are dated on or before (.*)$")
	public void assertFactAcctDatedOnOrBefore(@NonNull final String commaSeparatedIdentifiers, @NonNull final String lastDateAcct) throws Throwable
	{
		final ImmutableSet<TableRecordReference> recordRefs = identifiersResolver.getTableRecordReferencesOfCommaSeparatedIdentifiers(commaSeparatedIdentifiers);
		AccountingCucumberHelper.waitUtilPosted(recordRefs);

		final LocalDate lastDate = LocalDate.parse(lastDateAcct);
		final ImmutableListMultimap<TableRecordReference, I_Fact_Acct> recordsByDocument = factAcctDAO
				.list(toFactAcctQueries(recordRefs))
				.stream()
				.collect(ImmutableListMultimap.toImmutableListMultimap(record -> TableRecordReference.of(record.getAD_Table_ID(), record.getRecord_ID()), record -> record));
		for (final TableRecordReference recordRef : recordRefs)
		{
			final List<I_Fact_Acct> records = recordsByDocument.get(recordRef);
			assertThat(records).as("Fact_Acct records of %s", recordRef).isNotEmpty();
			for (final I_Fact_Acct record : records)
			{
				assertThat(extractDateAcct(record))
						.as("DateAcct of Fact_Acct_ID=%s of %s", record.getFact_Acct_ID(), recordRef)
						.isBeforeOrEqualTo(lastDate);
			}
		}
	}

	private LocalDate extractDateAcct(@NonNull final I_Fact_Acct record)
	{
		return InstantAndOrgId.ofTimestamp(record.getDateAcct(), OrgId.ofRepoIdOrAny(record.getAD_Org_ID())).toLocalDate(orgDAO::getTimeZone);
	}

	private static ImmutableList<FactAcctQuery> toFactAcctQueries(@NonNull final ImmutableSet<TableRecordReference> recordRefs)
	{
		return recordRefs.stream()
				.map(recordRef -> FactAcctQuery.builder().recordRef(recordRef).build())
				.collect(ImmutableList.toImmutableList());
	}

	@And("^Fact_Acct records balances for documents (.*) are matching$")
	public void assertBalances(
			@NonNull final String commaSeparatedIdentifiers,
			@NonNull final DataTable table) throws Throwable
	{
		final ImmutableSet<TableRecordReference> recordRefs = identifiersResolver.getTableRecordReferencesOfCommaSeparatedIdentifiers(commaSeparatedIdentifiers);
		AccountingCucumberHelper.waitUtilPosted(recordRefs);

		newFactAcctBalanceValidator()
				.factAcctTabularStringConverter(factAcctTabularStringConverter)
				.matchers(factAcctMatchersFactory.createBalanceMatchers(table, recordRefs))
				.validate();
	}

	/**
	 * Asserts the trial balance of an entire manufacturing order across ALL of its cost collectors.
	 * <p>
	 * Gathers every {@link org.eevolution.model.I_PP_Cost_Collector} of the given PP_Order (component issue, main-product
	 * receipt, co/by-product receipts, any cost-difference distribution), waits until each is posted, and:
	 * <ul>
	 *   <li>asserts the order balances overall — Σ AmtAcctDr == Σ AmtAcctCr across all its cost collectors;</li>
	 *   <li>asserts the per-account aggregated balances given in the DataTable (e.g. {@code P_WIP_Acct}
	 *   and {@code P_Asset_Acct} each net to 0 over the whole order once the co-product receipt capitalizes
	 *   its value to inventory instead of booking it to a P&amp;L variance account).</li>
	 * </ul>
	 * The DataTable uses the same columns as {@code Fact_Acct records balances for documents ... are matching}
	 * ({@code AccountConceptualName} plus any of {@code AmtAcctDr} / {@code AmtAcctCr} / {@code AcctBalance} / …).
	 * <p>
	 * Example:
	 * <pre>
	 * And Fact_Acct records balances over the whole PP_Order ppOrder are matching
	 *   | AccountConceptualName | AcctBalance |
	 *   | P_WIP_Acct            | 0           |
	 *   | P_Asset_Acct          | 0           |
	 * </pre>
	 *
	 * @param ppOrderIdentifier identifier of the PP_Order whose cost collectors are summed
	 * @param table             expected per-account aggregated balances
	 */
	@And("^Fact_Acct records balances over the whole PP_Order (.*) are matching$")
	public void assertBalancesOverWholePPOrder(
			@NonNull final String ppOrderIdentifier,
			@NonNull final DataTable table) throws Throwable
	{
		final PPOrderId ppOrderId = ppOrderTable.getId(ppOrderIdentifier);

		final ImmutableSet<TableRecordReference> recordRefs = costCollectorBL.getByOrderId(ppOrderId)
				.stream()
				.map(TableRecordReference::of)
				.collect(ImmutableSet.toImmutableSet());

		AccountingCucumberHelper.waitUtilPosted(recordRefs);

		// The whole manufacturing order must balance: Σ AmtAcctDr == Σ AmtAcctCr across ALL its cost collectors.
		assertWholeOrderDebitsEqualCredits(recordRefs);

		// Per-account aggregated balances (e.g. P_WIP_Acct / P_Asset_Acct each net to 0 over the order).
		newFactAcctBalanceValidator()
				.factAcctTabularStringConverter(factAcctTabularStringConverter)
				.matchers(factAcctMatchersFactory.createBalanceMatchers(table, recordRefs))
				.validate();
	}

	private void assertWholeOrderDebitsEqualCredits(@NonNull final ImmutableSet<TableRecordReference> recordRefs)
	{
		final FactAcctRecords records = FactAcctRecords.builder()
				.list(ImmutableList.copyOf(factAcctDAO.list(toFactAcctQueries(recordRefs))))
				.tabularStringConverter(factAcctTabularStringConverter)
				.build();

		assertThat(records.getAmtAcctDr())
				.as("Σ AmtAcctDr must equal Σ AmtAcctCr across all cost collectors of the PP_Order")
				.isEqualByComparingTo(records.getAmtAcctCr());
	}
}
