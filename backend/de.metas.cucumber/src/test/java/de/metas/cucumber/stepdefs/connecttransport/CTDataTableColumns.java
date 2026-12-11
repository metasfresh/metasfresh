package de.metas.cucumber.stepdefs.connecttransport;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.cucumber.stepdefs.DataTableRows;
import lombok.NonNull;
import lombok.experimental.UtilityClass;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Rejects a DataTable column that a Connect-Transport step does not read: a misspelled header would otherwise assert nothing.
 */
@UtilityClass
class CTDataTableColumns
{
	static void assertOnlyKnownColumns(@NonNull final DataTableRows rows, @NonNull final ImmutableSet<String> knownColumns)
	{
		final ImmutableList<String> unknownColumns = rows.getColumnNames()
				.stream()
				.filter(columnName -> !knownColumns.contains(columnName))
				.collect(ImmutableList.toImmutableList());
		assertThat(unknownColumns)
				.as("columns this step does not read - known ones are %s", knownColumns)
				.isEmpty();
	}
}
