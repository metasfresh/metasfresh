package de.metas.impexp.processing;

import com.google.common.collect.ImmutableSet;
import de.metas.impexp.ImportRecordsRequest;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.util.api.Params;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImportRunParamsTest
{
	@Test
	void test_toParams_fromParams_withBatchCursorRunTotalsAndExcludedIds()
	{
		final ImportRecordsRequest request = ImportRecordsRequest.builder()
				.importTableName("MyImportTable")
				.additionalParameters(ImportRunParams.builder()
						.importOnly(true)
						.batchCursor(new ImportBatchCursor(1000003, "", 42))
						.runTotals(new ImportRunTotals(9, 5, 7, 2))
						.excludedRecordIds(ImmutableSet.of(11, 12))
						.build()
						.toParams(Params.EMPTY))
				.build();

		final ImportRecordsRequest request2 = ImportRecordsRequest.ofParams(request.toParams());

		assertThat(request2).isEqualTo(request);
		final ImportRunParams runParams2 = ImportRunParams.ofParams(request2.toParams());
		assertThat(runParams2.isImportOnly()).isTrue();
		assertThat(runParams2.getBatchCursor()).isEqualTo(new ImportBatchCursor(1000003, "", 42));
		assertThat(runParams2.getRunTotals()).isEqualTo(new ImportRunTotals(9, 5, 7, 2));
		assertThat(runParams2.getExcludedRecordIds()).containsExactlyInAnyOrder(11, 12);
	}

	@Test
	void test_toParams_fromParams_withoutBatchCursor()
	{
		final ImportRecordsRequest request = ImportRecordsRequest.builder()
				.importTableName("MyImportTable")
				.build();

		final ImportRecordsRequest request2 = ImportRecordsRequest.ofParams(request.toParams());

		assertThat(request2).isEqualTo(request);
		final ImportRunParams runParams2 = ImportRunParams.ofParams(request2.toParams());
		assertThat(runParams2.isImportOnly()).isFalse();
		assertThat(runParams2.getBatchCursor()).isNull();
		assertThat(runParams2.getRunTotals()).isEqualTo(ImportRunTotals.ZERO);
		assertThat(runParams2.getExcludedRecordIds()).isEmpty();
		assertThat(request.toParams().hasParameter("BatchCursor_Record_ID")).isFalse();
		assertThat(request.toParams().hasParameter("ExcludedRecordIds")).isFalse();
	}

	@Test
	void test_existingAdditionalParametersSurviveRoundTrip()
	{
		final ImportRecordsRequest request = ImportRecordsRequest.builder()
				.importTableName("MyImportTable")
				.additionalParameters(ImportRunParams.builder()
						.batchCursor(new ImportBatchCursor(1, "A", 7))
						.build()
						.toParams(Params.builder().value("M_PriceList_Version_ID", 1234).build()))
				.build();

		final ImportRecordsRequest request2 = ImportRecordsRequest.ofParams(request.toParams());

		assertThat(request2.toParams().getParameterAsInt("M_PriceList_Version_ID", -1)).isEqualTo(1234);
		assertThat(ImportRunParams.ofParams(request2.toParams()).getBatchCursor()).isEqualTo(new ImportBatchCursor(1, "A", 7));
	}

	@Test
	void test_rebuildFromPreviousParams_withoutCursorAndExcludedIds_hasNoStaleValues()
	{
		final ImportRecordsRequest previous = ImportRecordsRequest.builder()
				.importTableName("MyImportTable")
				.additionalParameters(ImportRunParams.builder()
						.batchCursor(new ImportBatchCursor(1000003, "", 42))
						.excludedRecordIds(ImmutableSet.of(11, 12))
						.build()
						.toParams(Params.EMPTY))
				.build();

		final ImportRecordsRequest rebuilt = ImportRecordsRequest.builder()
				.importTableName("MyImportTable")
				.additionalParameters(ImportRunParams.NONE.toParams(previous.toParams()))
				.build();

		final ImportRunParams roundTripped = ImportRunParams.ofParams(ImportRecordsRequest.ofParams(rebuilt.toParams()).toParams());
		assertThat(roundTripped.getBatchCursor()).isNull();
		assertThat(roundTripped.getExcludedRecordIds()).isEmpty();
		assertThat(rebuilt.toParams().hasParameter("BatchCursor_Record_ID")).isFalse();
		assertThat(rebuilt.toParams().hasParameter("ExcludedRecordIds")).isFalse();
	}

	@Test
	void test_ofParams_malformedExcludedRecordIds_namesParamAndValue()
	{
		final Params params = Params.builder()
				.value("ImportTableName", "MyImportTable")
				.value("ExcludedRecordIds", "11,abc")
				.build();

		assertThatThrownBy(() -> ImportRunParams.ofParams(params))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("ExcludedRecordIds")
				.hasMessageContaining("abc");
	}
}
