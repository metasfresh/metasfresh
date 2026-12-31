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

package de.metas.cucumber.stepdefs.issue;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.metas.common.rest_api.v1.JsonError;
import de.metas.common.rest_api.v1.JsonErrorItem;
import de.metas.common.rest_api.v1.issue.JsonCreateIssueResponse;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.context.TestContext;
import de.metas.cucumber.stepdefs.rabbitMQ.RabbitMQ_StepDef;
import de.metas.error.AdIssueId;
import de.metas.logging.MetasfreshIssueAppender;
import de.metas.organization.OrgId;
import de.metas.process.PInstanceId;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.dao.impl.CompareQueryFilter;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_AD_Issue;
import org.compiere.model.I_AD_Org;
import org.compiere.model.I_AD_PInstance;
import org.compiere.model.X_AD_Issue;
import org.slf4j.LoggerFactory;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Steps around {@code AD_Issue}: creation through the REST API, and counting the issues that the code under test raises.
 */
@RequiredArgsConstructor
public class AD_Issue_StepDef
{
	@NonNull private final AD_Issue_StepDefData issueTable;
	@NonNull private final TestContext testContext;
	@NonNull private final RabbitMQ_StepDef rabbitMQStepDef;

	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	private PInstanceId pInstanceId;
	/** {@code null} if the AD_Issue table was empty when remembered */
	@Nullable private AdIssueId rememberedMaxIssueId;
	private boolean isExistingIssuesRemembered = false;
	@Nullable private MetasfreshIssueAppender issueAppenderAddedByScenario;

	/** Highest {@code AD_Issue_ID} before the error callback of this scenario: issues of earlier scenarios or runs never satisfy {@link #an_AD_Issue_with_summary_exists}. */
	private int maxAdIssueIdBeforeErrorCallback;

	@Given("I_AD_PInstance with id {int} is created")
	public void new_PInstanceId_is_created(final int pInstanceIdString)
	{
		pInstanceId = PInstanceId.ofRepoId(pInstanceIdString);
		final I_AD_PInstance pInstance = InterfaceWrapperHelper.newInstance(I_AD_PInstance.class);
		pInstance.setAD_PInstance_ID(pInstanceId.getRepoId());
		pInstance.setAD_Process_ID(150);
		pInstance.setRecord_ID(0);
		InterfaceWrapperHelper.save(pInstance);
	}

	@Then("a new metasfresh AD issue is created")
	public void new_metasfresh_ad_issue_is_created() throws IOException
	{
		final String responseJson = testContext.getApiResponse().getContent();
		final ObjectMapper mapper = new ObjectMapper();

		final JsonCreateIssueResponse response = mapper.readValue(responseJson, JsonCreateIssueResponse.class);
		final List<JsonErrorItem> requestErrorItemList = mapper.readValue(testContext.getRequestPayload(), JsonError.class).getErrors();
		assertThat(requestErrorItemList).isNotNull();
		final JsonErrorItem jsonErrorItem = requestErrorItemList.get(0);
		assertThat(jsonErrorItem).isNotNull();

		final AdIssueId adIssueId = AdIssueId.ofRepoId(response.getIds().get(0).getIssueId().getValue());
		final I_AD_Issue issue = queryBL
				.createQueryBuilderOutOfTrx(I_AD_Issue.class)
				.addEqualsFilter(I_AD_Issue.COLUMNNAME_AD_Issue_ID, adIssueId)
				.create()
				.firstOnlyOptional(I_AD_Issue.class).orElse(null);

		final I_AD_Org adOrg = Services.get(IQueryBL.class)
				.createQueryBuilder(I_AD_Org.class)
				.addEqualsFilter(I_AD_Org.COLUMNNAME_Value, jsonErrorItem.getOrgCode())
				.create()
				.firstOnly(I_AD_Org.class);

		final OrgId orgId = adOrg != null ? OrgId.ofRepoId(adOrg.getAD_Org_ID()) : OrgId.ANY;

		assertThat(issue).isNotNull();
		assertThat(issue.getStackTrace()).isEqualTo(jsonErrorItem.getStackTrace().replace("java.lang.", ""));
		assertThat(issue.getSourceMethodName()).isEqualTo(jsonErrorItem.getSourceMethodName());
		assertThat(issue.getSourceClassName()).isEqualTo(jsonErrorItem.getSourceClassName());
		assertThat(issue.getIssueSummary()).isEqualTo(jsonErrorItem.getMessage());
		assertThat(issue.getIssueCategory()).isEqualTo(jsonErrorItem.getIssueCategory());
		assertThat(issue.getAD_PInstance_ID()).isEqualTo(pInstanceId.getRepoId());
		assertThat(orgId).isNotNull();
		assertThat(issue.getAD_Org_ID()).isEqualTo(orgId.getRepoId());
	}

	/** Called right before the step under test raises the issue, see {@link #an_AD_Issue_with_summary_exists}. */
	public void rememberMaxAdIssueId()
	{
		maxAdIssueIdBeforeErrorCallback = retrieveMaxAdIssueId();
	}

	private int retrieveMaxAdIssueId()
	{
		final I_AD_Issue lastIssue = queryBL.createQueryBuilderOutOfTrx(I_AD_Issue.class)
				.orderByDescending(I_AD_Issue.COLUMNNAME_AD_Issue_ID)
				.create()
				.first(I_AD_Issue.class);
		return lastIssue != null ? lastIssue.getAD_Issue_ID() : 0;
	}

	/**
	 * Polls until an {@code AD_Issue} with exactly the given {@code IssueSummary} exists that was created after the error callback of this scenario (see {@link #rememberMaxAdIssueId()}).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>IssueSummary</b> — (required) the complete issue summary text<br>
	 * @cucumber.example
	 * <pre>
	 * Then after not more than 60s, an AD_Issue with the following IssueSummary exists
	 *   | IssueSummary          |
	 *   | External system error |
	 * </pre>
	 */
	@Then("^after not more than (.*)s, an AD_Issue with the following IssueSummary exists$")
	public void an_AD_Issue_with_summary_exists(final int timeoutSec, @NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final String issueSummary = row.getAsString(I_AD_Issue.COLUMNNAME_IssueSummary);
			StepDefUtil.tryAndWait(timeoutSec, 1000, () -> queryBL
					.createQueryBuilderOutOfTrx(I_AD_Issue.class)
					.addEqualsFilter(I_AD_Issue.COLUMNNAME_IssueSummary, issueSummary)
					.addCompareFilter(I_AD_Issue.COLUMNNAME_AD_Issue_ID, CompareQueryFilter.Operator.GREATER, maxAdIssueIdBeforeErrorCallback)
					.create()
					.anyMatch());
		});
	}

	@And("validate AD_Issue")
	public void validate_AD_Issue(@NonNull final DataTable dataTable)
	{
		for (final Map<String, String> row : dataTable.asMaps())
		{
			final String issueIdentifier = DataTableUtil.extractStringForColumnName(row, I_AD_Issue.COLUMNNAME_AD_Issue_ID + "." + StepDefConstants.TABLECOLUMN_IDENTIFIER);
			final I_AD_Issue issue = issueTable.get(issueIdentifier);

			final String issueSummary = DataTableUtil.extractStringForColumnName(row, I_AD_Issue.COLUMNNAME_IssueSummary);
			final boolean containsSummary = issue.getIssueSummary().contains(issueSummary);
			assertThat(containsSummary).isTrue();
		}
	}

	/**
	 * The cucumber infrastructure has no AD_ISSUE appender ("MetasfreshIssueAppender is NOT configured"), so error logs create no AD_Issue.
	 * This step adds it to the root logger and enables it, as the app server and the webapi do
	 * ({@code de/metas/logging/defaults.xml}, {@code ApplicationReadyListener#enableIssueReporting}). It is removed again after the scenario.
	 * <p>
	 * Example:
	 * <pre>{@code
	 * And the AD_Issue log appender is active like on the servers
	 * }</pre>
	 */
	@Given("the AD_Issue log appender is active like on the servers")
	public void activate_issue_log_appender()
	{
		assertThat(MetasfreshIssueAppender.get()).as("MetasfreshIssueAppender already configured").isNull();

		final LoggerContext loggerContext = (LoggerContext)LoggerFactory.getILoggerFactory();
		final MetasfreshIssueAppender appender = new MetasfreshIssueAppender();
		appender.setName("AD_ISSUE");
		appender.setContext(loggerContext);
		appender.start();
		loggerContext.getLogger(Logger.ROOT_LOGGER_NAME).addAppender(appender);
		appender.enableIssueReporting();
		issueAppenderAddedByScenario = appender;
	}

	@After
	public void removeIssueLogAppender()
	{
		if (issueAppenderAddedByScenario == null)
		{
			return;
		}
		final LoggerContext loggerContext = (LoggerContext)LoggerFactory.getILoggerFactory();
		loggerContext.getLogger(Logger.ROOT_LOGGER_NAME).detachAppender(issueAppenderAddedByScenario);
		issueAppenderAddedByScenario.stop();
		issueAppenderAddedByScenario = null;
	}

	/**
	 * Remembers the highest existing AD_Issue_ID. A snapshot is used instead of a timestamp because scenarios run on a
	 * fixed {@code SystemTime}, which freezes {@code AD_Issue.Created}, so "created since" cannot be told by time.
	 * New AD_Issue records get higher ids.
	 * <p>
	 * Example, before the step that raises the issue:
	 * <pre>{@code
	 * And the existing AD_Issue records are remembered
	 * }</pre>
	 */
	@And("the existing AD_Issue records are remembered")
	public void remember_existing_AD_Issues()
	{
		rememberedMaxIssueId = retrieveMaxIssueIdOrNull();
		isExistingIssuesRemembered = true;
	}

	/**
	 * Asserts that no AD_Issue was created since {@code the existing AD_Issue records are remembered}.
	 * Waits for the material and async queues to drain first, because issues are raised by asynchronous event handlers.
	 * Accounting (posting) issues are ignored: they stem from the asynchronous posting of documents created in the scenario's background
	 * (e.g. a completed PP_Product_BOM has no accountable document) and are unrelated to what the scenario verifies.
	 * <p>
	 * Example:
	 * <pre>{@code
	 * Then no AD_Issue was created since the existing AD_Issue records were remembered
	 * }</pre>
	 */
	@Then("no AD_Issue was created since the existing AD_Issue records were remembered")
	public void no_AD_Issue_created_since_remembered() throws InterruptedException
	{
		assertNoIssueCreatedSinceRemembered(null);
	}

	/**
	 * Asserts that no AD_Issue whose {@code IssueSummary} contains the given text was created since {@code the existing AD_Issue records are remembered}.
	 * Other new issues are not looked at. Same waiting and same exclusion of accounting issues as the step without text.
	 * <p>
	 * Example:
	 * <pre>{@code
	 * Then no AD_Issue with IssueSummary containing "falls from" was created since the existing AD_Issue records were remembered
	 * }</pre>
	 */
	@Then("no AD_Issue with IssueSummary containing {string} was created since the existing AD_Issue records were remembered")
	public void no_AD_Issue_with_summary_created_since_remembered(@NonNull final String issueSummaryPart) throws InterruptedException
	{
		assertNoIssueCreatedSinceRemembered(issueSummaryPart);
	}

	/**
	 * Asserts that exactly one AD_Issue whose {@code IssueSummary} contains the given text was created since
	 * {@code the existing AD_Issue records are remembered}, and that it has a stack trace. Other new issues are not looked at.
	 * Same waiting and same exclusion of accounting issues as the step without text.
	 * <p>
	 * Example:
	 * <pre>{@code
	 * Then exactly one AD_Issue with IssueSummary containing "falls from 60.000 to -6.000" was created since the existing AD_Issue records were remembered
	 * }</pre>
	 */
	@Then("exactly one AD_Issue with IssueSummary containing {string} was created since the existing AD_Issue records were remembered")
	public void one_AD_Issue_with_summary_created_since_remembered(@NonNull final String issueSummaryPart) throws InterruptedException
	{
		final List<I_AD_Issue> newIssues = retrieveIssuesCreatedSinceRemembered(issueSummaryPart);

		assertThat(newIssues).as("AD_Issue records with IssueSummary containing '" + issueSummaryPart + "'").hasSize(1);
		assertThat(newIssues.get(0).getStackTrace()).as("AD_Issue.StackTrace").isNotBlank();
	}

	private void assertNoIssueCreatedSinceRemembered(@Nullable final String issueSummaryPart) throws InterruptedException
	{
		final List<String> newIssues = retrieveIssuesCreatedSinceRemembered(issueSummaryPart).stream()
				.map(issue -> issue.getAD_Issue_ID() + ": " + issue.getIssueSummary())
				.collect(Collectors.toList());
		assertThat(newIssues)
				.as("AD_Issue records created since they were remembered" + (issueSummaryPart != null ? ", IssueSummary containing '" + issueSummaryPart + "'" : ""))
				.isEmpty();
	}

	/**
	 * Waits for the async queues to drain (issues are raised by asynchronous event handlers), then returns the non-accounting issues
	 * created since they were remembered, optionally only those whose {@code IssueSummary} contains the given text.
	 */
	private List<I_AD_Issue> retrieveIssuesCreatedSinceRemembered(@Nullable final String issueSummaryPart) throws InterruptedException
	{
		rabbitMQStepDef.wait_empty_all_queues();

		assertThat(isExistingIssuesRemembered)
				.as("Step 'the existing AD_Issue records are remembered' must run first")
				.isTrue();

		final IQueryBuilder<I_AD_Issue> queryBuilder = queryBL.createQueryBuilderOutOfTrx(I_AD_Issue.class)
				.addCompareFilter(I_AD_Issue.COLUMNNAME_AD_Issue_ID, CompareQueryFilter.Operator.GREATER, rememberedMaxIssueId != null ? rememberedMaxIssueId.getRepoId() : 0)
				.addNotEqualsFilter(I_AD_Issue.COLUMNNAME_IssueCategory, X_AD_Issue.ISSUECATEGORY_Accounting)
				.orderBy(I_AD_Issue.COLUMNNAME_AD_Issue_ID);
		if (issueSummaryPart != null)
		{
			queryBuilder.addStringLikeFilter(I_AD_Issue.COLUMNNAME_IssueSummary, issueSummaryPart, false);
		}
		return queryBuilder.create().list(I_AD_Issue.class);
	}

	@Nullable
	private AdIssueId retrieveMaxIssueIdOrNull()
	{
		final int maxIssueId = queryBL.createQueryBuilderOutOfTrx(I_AD_Issue.class)
				.create()
				.maxInt(I_AD_Issue.COLUMNNAME_AD_Issue_ID);
		return AdIssueId.ofRepoIdOrNull(maxIssueId);
	}
}
