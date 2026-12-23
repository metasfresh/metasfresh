package de.metas.impexp.processing;

import com.google.common.collect.ImmutableSet;
import de.metas.util.StringUtils;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.util.api.IParams;
import org.adempiere.util.api.Params;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * State of a chained import run, carried from one work package to the next as process parameters.
 */
@Value
public class ImportRunParams
{
	public static final ImportRunParams NONE = builder().build();

	private static final String PARAM_ImportOnly = "ImportOnly";

	private static final String PARAM_BatchCursor_AD_Org_ID = "BatchCursor_AD_Org_ID";
	private static final String PARAM_BatchCursor_Value = "BatchCursor_Value";
	private static final String PARAM_BatchCursor_Record_ID = "BatchCursor_Record_ID";

	private static final String PARAM_RunCountImportedRows = "RunCountImportedRows";
	private static final String PARAM_RunCountInserted = "RunCountInserted";
	private static final String PARAM_RunCountUpdated = "RunCountUpdated";
	private static final String PARAM_RunCountUnflaggedRows = "RunCountUnflaggedRows";

	private static final String PARAM_ExcludedRecordIds = "ExcludedRecordIds";

	private static final ImmutableSet<String> ALL_PARAM_NAMES = ImmutableSet.of(
			PARAM_ImportOnly,
			PARAM_BatchCursor_AD_Org_ID, PARAM_BatchCursor_Value, PARAM_BatchCursor_Record_ID,
			PARAM_RunCountImportedRows, PARAM_RunCountInserted, PARAM_RunCountUpdated, PARAM_RunCountUnflaggedRows,
			PARAM_ExcludedRecordIds);

	/** import the next batch of already validated rows, without validating */
	boolean importOnly;
	/** the batch starts strictly after this position; {@code null} = the first batch */
	@Nullable ImportBatchCursor batchCursor;
	/** totals of the previous batches of the run */
	@NonNull ImportRunTotals runTotals;
	/** import rows that the batches of the run shall not select (rows of a failed batch that could not be flagged) */
	@NonNull ImmutableSet<Integer> excludedRecordIds;

	@Builder
	private ImportRunParams(
			final boolean importOnly,
			@Nullable final ImportBatchCursor batchCursor,
			@Nullable final ImportRunTotals runTotals,
			@Nullable final ImmutableSet<Integer> excludedRecordIds)
	{
		this.importOnly = importOnly;
		this.batchCursor = batchCursor;
		this.runTotals = runTotals != null ? runTotals : ImportRunTotals.ZERO;
		this.excludedRecordIds = excludedRecordIds != null ? excludedRecordIds : ImmutableSet.of();
	}

	public static ImportRunParams ofParams(@NonNull final IParams params)
	{
		return builder()
				.importOnly(params.getParameterAsBool(PARAM_ImportOnly))
				.batchCursor(extractBatchCursor(params))
				.runTotals(new ImportRunTotals(
						params.getParameterAsInt(PARAM_RunCountImportedRows, 0),
						params.getParameterAsInt(PARAM_RunCountInserted, 0),
						params.getParameterAsInt(PARAM_RunCountUpdated, 0),
						params.getParameterAsInt(PARAM_RunCountUnflaggedRows, 0)))
				.excludedRecordIds(extractExcludedRecordIds(params))
				.build();
	}

	/**
	 * @return a copy of the given params, with this run state instead of any run state they contain
	 */
	public Params toParams(@NonNull final IParams params)
	{
		final Params.ParamsBuilder builder = Params.builder();
		for (final String name : params.getParameterNames())
		{
			if (!ALL_PARAM_NAMES.contains(name))
			{
				builder.valueObj(name, params.getParameterAsObject(name));
			}
		}

		builder.value(PARAM_ImportOnly, importOnly)
				.value(PARAM_RunCountImportedRows, runTotals.getCountImportedRows())
				.value(PARAM_RunCountInserted, runTotals.getCountInserted())
				.value(PARAM_RunCountUpdated, runTotals.getCountUpdated())
				.value(PARAM_RunCountUnflaggedRows, runTotals.getCountUnflaggedRows());
		if (batchCursor != null)
		{
			builder.value(PARAM_BatchCursor_AD_Org_ID, batchCursor.getAdOrgId())
					.value(PARAM_BatchCursor_Value, batchCursor.getGroupValue())
					.value(PARAM_BatchCursor_Record_ID, batchCursor.getImportRecordId());
		}
		if (!excludedRecordIds.isEmpty())
		{
			builder.value(PARAM_ExcludedRecordIds, excludedRecordIds.stream().map(String::valueOf).collect(Collectors.joining(",")));
		}
		return builder.build();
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
				.map(ImportRunParams::parseExcludedRecordId)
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
}
