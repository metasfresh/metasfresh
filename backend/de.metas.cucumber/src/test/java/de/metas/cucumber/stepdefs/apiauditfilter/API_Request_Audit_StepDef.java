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

package de.metas.cucumber.stepdefs.apiauditfilter;

import de.metas.audit.apirequest.request.ApiRequestAudit;
import de.metas.audit.apirequest.request.ApiRequestAuditId;
import de.metas.audit.apirequest.request.ApiRequestAuditRepository;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.context.TestContext;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.impl.CompareQueryFilter;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_API_Request_Audit;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

public class API_Request_Audit_StepDef
{
	private final ApiRequestAuditRepository apiRequestAuditRepository = SpringContextHolder.instance.getBean(ApiRequestAuditRepository.class);
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	private final TestContext testContext;

	public API_Request_Audit_StepDef(@NonNull final TestContext testContext)
	{
		this.testContext = testContext;
	}

	@And("^after not more than (.*)s, there are added records in API_Request_Audit$")
	public void validate_API_Request_Audit_with_timeout(final int timeoutSec, @NonNull final DataTable table) throws InterruptedException
	{
		validateApiRequestAudit(table, timeoutSec);
	}

	@And("there are added records in API_Request_Audit")
	public void directly_validate_API_Request_Audit(@NonNull final DataTable table) throws InterruptedException
	{
		validateApiRequestAudit(table, null);
	}

	private int rememberedLastApiRequestAuditId = 0;

	/**
	 * Remembers the newest API_Request_Audit record, so that "no API_Request_Audit record stores the text" looks at the records of this scenario only.
	 *
	 * <p><b>Gherkin usage example</b>:
	 * <pre>{@code
	 * Given the newest API_Request_Audit record is remembered
	 * }</pre>
	 */
	@And("the newest API_Request_Audit record is remembered")
	public void remember_newest_API_Request_Audit()
	{
		rememberedLastApiRequestAuditId = queryBL.createQueryBuilder(I_API_Request_Audit.class)
				.create()
				.maxInt(I_API_Request_Audit.COLUMNNAME_API_Request_Audit_ID);
	}

	/**
	 * Asserts that no API request stored after the remembered one contains the text in its body: the proof that the audit did not keep the request.
	 *
	 * <p><b>Gherkin usage example</b>:
	 * <pre>{@code
	 * And no API_Request_Audit record stores the text 'my-unique-marker'
	 * }</pre>
	 */
	@And("no API_Request_Audit record stores the text {string}")
	public void no_API_Request_Audit_stores_text(@NonNull final String text)
	{
		final List<I_API_Request_Audit> storing = queryBL.createQueryBuilder(I_API_Request_Audit.class)
				.addCompareFilter(I_API_Request_Audit.COLUMNNAME_API_Request_Audit_ID, CompareQueryFilter.Operator.GREATER, rememberedLastApiRequestAuditId)
				.addStringLikeFilter(I_API_Request_Audit.COLUMNNAME_Body, "%" + text + "%", false)
				.create()
				.list();
		assertThat(storing).as("API_Request_Audit records whose body contains '%s'", text).isEmpty();
	}

	/**
	 * Asserts that the LAST response was neither audited nor wrapped: an audited request gets an API_Request_Audit_ID (wrapped into the body of the response, or in
	 * a header), and the REST helper reads it from there into the context, so a request that matched no bypass config has one.
	 *
	 * <p><b>Gherkin usage example</b>:
	 * <pre>{@code
	 * And the last REST-API response carries no API_Request_Audit_ID
	 * }</pre>
	 */
	@And("the last REST-API response carries no API_Request_Audit_ID")
	public void last_response_has_no_API_Request_Audit_ID()
	{
		assertThat(testContext.getApiResponse().getRequestId()).as("API_Request_Audit_ID of the last response").isNull();
	}

	@And("on API_Request_Audit record we update the statusCode value from path")
	public void update_API_Request_Audit(@NonNull final DataTable table)
	{
		final ApiRequestAuditId requestId = testContext.getApiResponse().getRequestId();
		assertThat(requestId).isNotNull();

		final Map<String, String> row = table.asMaps().get(0);

		final String statusCode = DataTableUtil.extractStringForColumnName(row, "statusCode");

		final ApiRequestAudit existingApiRequestAudit = apiRequestAuditRepository.getById(requestId);

		final String existingPath = existingApiRequestAudit.getPath();

		assertThat(existingPath).isNotNull();

		final String updatedPath = existingPath.replace("404", statusCode);

		final ApiRequestAudit updatedApiRequestAudit = existingApiRequestAudit.toBuilder()
				.path(updatedPath)
				.build();

		apiRequestAuditRepository.save(updatedApiRequestAudit);
	}

	@And("^after not more than (.*)s, find and add last API_Request_Audit_ID to context$")
	public void get_last_API_Request_Audit_Id(final int timeoutSec) throws InterruptedException
	{
		StepDefUtil.tryAndWait(timeoutSec, 500, () -> this.getLastApiRequestAuditId().isPresent());

		final ApiRequestAuditId apiRequestAuditId = this.getLastApiRequestAuditId()
				.map(I_API_Request_Audit::getAPI_Request_Audit_ID)
				.map(ApiRequestAuditId::ofRepoId)
				.orElse(null);

		assertThat(apiRequestAuditId).isNotNull();

		testContext.setApiResponse(testContext
				.getApiResponse()
				.toBuilder()
				.requestId(apiRequestAuditId)
				.build());
	}

	@And("^get the API_Request_Audit_ID which was returned from the preceding API-call, insert it into the endpointPath (.*) and store that path in context$")
	public void store_auditRequestResponse_endpointPath_in_context(@NonNull final String endpointPath)
	{
		final String regex = "@[a-zA-Z\\d_-]+@";

		final Pattern pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
		final Matcher matcher = pattern.matcher(endpointPath);

		final ApiRequestAuditId requestId = testContext.getApiResponse().getRequestId();
		assertThat(requestId).isNotNull();
		final String resolvedEndpointPath = matcher.replaceAll(String.valueOf(requestId.getRepoId()));

		testContext.setEndpointPath(resolvedEndpointPath);
	}

	private boolean isApiAuditRequestFound(@NonNull final ApiRequestAuditId apiRequestAuditId, @NonNull final String[] allowedStatuses)
	{
		return queryBL
				.createQueryBuilder(I_API_Request_Audit.class)
				.addEqualsFilter(I_API_Request_Audit.COLUMN_API_Request_Audit_ID, apiRequestAuditId)
				.addInArrayFilter(I_API_Request_Audit.COLUMNNAME_Status, allowedStatuses)
				.create()
				.firstOnlyOptional(I_API_Request_Audit.class)
				.isPresent();
	}

	@NonNull
	private Optional<I_API_Request_Audit> getLastApiRequestAuditId()
	{
		return queryBL.createQueryBuilder(I_API_Request_Audit.class)
				.addOnlyActiveRecordsFilter()
				.orderByDescending(I_API_Request_Audit.COLUMNNAME_API_Request_Audit_ID)
				.create()
				.firstOptional(I_API_Request_Audit.class);
	}

	private void validateApiRequestAudit(@NonNull final DataTable table, @Nullable final Integer timeoutSec) throws InterruptedException
	{
		final ApiRequestAuditId requestId = testContext.getApiResponse().getRequestId();
		assertThat(requestId).isNotNull();

		final Map<String, String> row = table.asMaps().get(0);

		final String method = DataTableUtil.extractStringForColumnName(row, "Method");
		final String path = DataTableUtil.extractStringForColumnName(row, "Path");
		final String name = DataTableUtil.extractStringForColumnName(row, "AD_User.Name");

		final String statuses = DataTableUtil.extractStringForColumnName(row, "Status");
		final String[] allowedStatuses = statuses.split(" *OR *");

		if (timeoutSec != null)
		{
			StepDefUtil.tryAndWait(timeoutSec, 500, () -> isApiAuditRequestFound(requestId, allowedStatuses));
		}

		final I_API_Request_Audit requestAuditRecord = InterfaceWrapperHelper.load(requestId, I_API_Request_Audit.class);

		assertThat(requestAuditRecord).isNotNull();
		assertThat(requestAuditRecord.getPath()).contains(path);
		assertThat(requestAuditRecord.getMethod()).contains(method);
		assertThat(requestAuditRecord.getStatus()).isIn((Object[])allowedStatuses);

		final I_AD_User adUserRecord = InterfaceWrapperHelper.load(requestAuditRecord.getAD_User_ID(), I_AD_User.class);

		assertThat(adUserRecord).isNotNull();
		assertThat(name).isEqualTo(adUserRecord.getLogin());
	}
}