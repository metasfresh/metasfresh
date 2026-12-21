package de.metas.impexp.processing;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ImportRunTotalsTest
{
	@Test
	void test_runTotals_add()
	{
		assertThat(ImportRunTotals.ZERO.add(9, 5, 7, 2)).isEqualTo(new ImportRunTotals(9, 5, 7, 2));
		assertThat(new ImportRunTotals(1, 1, 1, 1).add(1, 2, 3, 4)).isEqualTo(new ImportRunTotals(2, 3, 4, 5));
	}
}
