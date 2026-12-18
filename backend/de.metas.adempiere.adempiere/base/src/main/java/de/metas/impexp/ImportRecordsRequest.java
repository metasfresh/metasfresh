package de.metas.impexp;

import com.google.common.collect.ImmutableSet;
import de.metas.impexp.processing.IImportProcess;
import de.metas.impexp.processing.ImportBatchCursor;
import de.metas.impexp.processing.ImportRunTotals;
import de.metas.process.PInstanceId;
import de.metas.user.UserId;
import de.metas.util.StringUtils;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.ad.dao.QueryLimit;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.service.ClientId;
import org.adempiere.util.api.IParams;
import org.adempiere.util.api.Params;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.stream.Collectors;

/*
 * #%L
 * de.metas.adempiere.adempiere.base
 * %%
 * Copyright (C) 2020 metas GmbH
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
 * Request for Import Phase 2,
 * i.e. the actual import, where we are iterating records one by one, group them and actually import them.
 */
@Value
public class ImportRecordsRequest
{
	private static final String PARAM_ImportTableName = "ImportTableName";
	@NonNull String importTableName;

	private static final String PARAM_AD_Client_ID = "AD_Client_ID";
	@NonNull ClientId clientId;

	private static final String PARAM_Selection_ID = IImportProcess.PARAM_Selection_ID;
	@Nullable PInstanceId selectionId;

	private static final String PARAM_Limit = "Limit";
	@NonNull QueryLimit limit;

	private static final String PARAM_NotifyUserId = "NotifyUserId";
	@Nullable UserId notifyUserId;

	private static final String PARAM_IsDocComplete = IImportProcess.PARAM_IsDocComplete;
	boolean completeDocuments;

	private static final String PARAM_ImportOnly = "ImportOnly";
	boolean importOnly;

	private static final String PARAM_BatchCursor_AD_Org_ID = "BatchCursor_AD_Org_ID";
	private static final String PARAM_BatchCursor_Value = "BatchCursor_Value";
	private static final String PARAM_BatchCursor_Record_ID = "BatchCursor_Record_ID";
	@Nullable ImportBatchCursor batchCursor;

	private static final String PARAM_RunCountImportedRows = "RunCountImportedRows";
	private static final String PARAM_RunCountInserted = "RunCountInserted";
	private static final String PARAM_RunCountUpdated = "RunCountUpdated";
	private static final String PARAM_RunCountUnflaggedRows = "RunCountUnflaggedRows";
	@NonNull ImportRunTotals runTotals;

	private static final String PARAM_ExcludedRecordIds = "ExcludedRecordIds";
	@NonNull ImmutableSet<Integer> excludedRecordIds;

	/** params written only when the matching field is set; never carried over from {@code additionalParameters} */
	private static final ImmutableSet<String> DERIVED_OPTIONAL_PARAMS = ImmutableSet.of(
			PARAM_BatchCursor_AD_Org_ID, PARAM_BatchCursor_Value, PARAM_BatchCursor_Record_ID, PARAM_ExcludedRecordIds);

	@NonNull Params additionalParameters;

	@Builder
	private ImportRecordsRequest(
			@NonNull final String importTableName,
			@Nullable ClientId clientId,
			@Nullable final PInstanceId selectionId,
			@Nullable QueryLimit limit,
			@Nullable final UserId notifyUserId,
			final boolean completeDocuments,
			final boolean importOnly,
			@Nullable final ImportBatchCursor batchCursor,
			@Nullable final ImportRunTotals runTotals,
			@Nullable final ImmutableSet<Integer> excludedRecordIds,
			@Nullable Params additionalParameters)
	{
		this.importTableName = importTableName;
		this.clientId = clientId != null ? clientId : ClientId.METASFRESH;
		this.selectionId = selectionId;
		this.limit = limit != null ? limit : QueryLimit.NO_LIMIT;
		this.notifyUserId = notifyUserId;
		this.completeDocuments = completeDocuments;
		this.importOnly = importOnly;
		this.batchCursor = batchCursor;
		this.runTotals = runTotals != null ? runTotals : ImportRunTotals.ZERO;
		this.excludedRecordIds = excludedRecordIds != null ? excludedRecordIds : ImmutableSet.of();

		final Params.ParamsBuilder paramsBuilder = Params.builder();
		copyAdditionalParametersExceptDerived(paramsBuilder, additionalParameters);
		paramsBuilder
				.value(PARAM_ImportTableName, this.importTableName)
				.value(PARAM_AD_Client_ID, this.clientId)
				.value(PARAM_Selection_ID, this.selectionId)
				.value(PARAM_Limit, this.limit.toIntOrZero())
				.value(PARAM_NotifyUserId, this.notifyUserId)
				.value(PARAM_IsDocComplete, this.completeDocuments)
				.value(PARAM_ImportOnly, this.importOnly)
				.value(PARAM_RunCountImportedRows, this.runTotals.getCountImportedRows())
				.value(PARAM_RunCountInserted, this.runTotals.getCountInserted())
				.value(PARAM_RunCountUpdated, this.runTotals.getCountUpdated())
				.value(PARAM_RunCountUnflaggedRows, this.runTotals.getCountUnflaggedRows());
		if (this.batchCursor != null)
		{
			paramsBuilder
					.value(PARAM_BatchCursor_AD_Org_ID, this.batchCursor.getAdOrgId())
					.value(PARAM_BatchCursor_Value, this.batchCursor.getGroupValue())
					.value(PARAM_BatchCursor_Record_ID, this.batchCursor.getImportRecordId());
		}
		if (!this.excludedRecordIds.isEmpty())
		{
			paramsBuilder.value(PARAM_ExcludedRecordIds, this.excludedRecordIds.stream().map(String::valueOf).collect(Collectors.joining(",")));
		}
		this.additionalParameters = paramsBuilder.build();
	}

	public Params toParams() {return additionalParameters;}

	/**
	 * Copies the given params but skips the ones that are always derived from {@link #batchCursor} / {@link #excludedRecordIds},
	 * so that a request rebuilt from a previous request's {@link #toParams()} does not keep the previous cursor / excluded IDs.
	 */
	private static void copyAdditionalParametersExceptDerived(@NonNull final Params.ParamsBuilder to, @Nullable final Params from)
	{
		if (from == null)
		{
			return;
		}
		for (final String name : from.getParameterNames())
		{
			if (DERIVED_OPTIONAL_PARAMS.contains(name))
			{
				continue;
			}
			to.valueObj(name, from.getParameterAsObject(name));
		}
	}

	@Nullable
	private static ImportBatchCursor extractBatchCursor(@NonNull final IParams params)
	{
		final int recordId = params.getParameterAsInt(PARAM_BatchCursor_Record_ID, 0);
		if (recordId <= 0)
		{
			return null;
		}
		final String groupValue = params.getParameterAsString(PARAM_BatchCursor_Value);
		return new ImportBatchCursor(
				params.getParameterAsInt(PARAM_BatchCursor_AD_Org_ID, 0),
				groupValue != null ? groupValue : "",
				recordId);
	}

	private static ImmutableSet<Integer> extractExcludedRecordIds(@NonNull final IParams params)
	{
		final String str = StringUtils.trimBlankToNull(params.getParameterAsString(PARAM_ExcludedRecordIds));
		if (str == null)
		{
			return ImmutableSet.of();
		}
		return Arrays.stream(str.split(","))
				.map(String::trim)
				.filter(token -> !token.isEmpty())
				.map(ImportRecordsRequest::parseExcludedRecordId)
				.collect(ImmutableSet.toImmutableSet());
	}

	private static Integer parseExcludedRecordId(@NonNull final String token)
	{
		try
		{
			return Integer.valueOf(token);
		}
		catch (final NumberFormatException ex)
		{
			throw new AdempiereException("Invalid value `" + token + "` in param `" + PARAM_ExcludedRecordIds + "`", ex)
					.setParameter(PARAM_ExcludedRecordIds, token);
		}
	}

	public static ImportRecordsRequest ofParams(@NonNull final IParams params)
	{
		final String importTableName = StringUtils.trimBlankToNull(params.getParameterAsString(PARAM_ImportTableName));
		if (importTableName == null)
		{
			throw new AdempiereException("Param `" + PARAM_ImportTableName + "` not found in " + params);
		}

		return builder()
				.importTableName(importTableName)
				.clientId(params.getParameterAsId(PARAM_AD_Client_ID, ClientId.class, ClientId.METASFRESH))
				.selectionId(params.getParameterAsId(PARAM_Selection_ID, PInstanceId.class))
				.limit(QueryLimit.ofNullableOrNoLimit(params.getParameterAsInt(PARAM_Limit, 0)))
				.notifyUserId(params.getParameterAsId(PARAM_NotifyUserId, UserId.class))
				.completeDocuments(params.getParameterAsBool(PARAM_IsDocComplete))
				.importOnly(params.getParameterAsBool(PARAM_ImportOnly))
				.batchCursor(extractBatchCursor(params))
				.runTotals(new ImportRunTotals(
						params.getParameterAsInt(PARAM_RunCountImportedRows, 0),
						params.getParameterAsInt(PARAM_RunCountInserted, 0),
						params.getParameterAsInt(PARAM_RunCountUpdated, 0),
						params.getParameterAsInt(PARAM_RunCountUnflaggedRows, 0)))
				.excludedRecordIds(extractExcludedRecordIds(params))
				.additionalParameters(Params.copyOf(params))
				.build();
	}
}
