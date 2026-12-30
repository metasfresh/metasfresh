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

package de.metas.cucumber.stepdefs;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class ValueAndNameTest
{
	private static final int NAMES_PER_THREAD = 10_000;

	/** Length of an ISO instant with milliseconds; the names go into columns as short as 40 characters, together with a prefix. */
	private static final int MAX_LENGTH = "2026-07-01T09:00:00.123Z".length();

	private static List<String> generateNames()
	{
		return IntStream.range(0, NAMES_PER_THREAD)
				.mapToObj(i -> ValueAndName.unique().getName())
				.collect(Collectors.toList());
	}

	@Test
	void unique_inTightLoop()
	{
		assertThat(generateNames()).doesNotHaveDuplicates();
	}

	@Test
	void unique_fromTwoThreads() throws Exception
	{
		final ExecutorService executor = Executors.newFixedThreadPool(2);
		try
		{
			final Callable<List<String>> task = ValueAndNameTest::generateNames;
			final Future<List<String>> names1 = executor.submit(task);
			final Future<List<String>> names2 = executor.submit(task);

			final List<String> allNames = names1.get();
			allNames.addAll(names2.get());
			assertThat(allNames).hasSize(2 * NAMES_PER_THREAD).doesNotHaveDuplicates();
		}
		finally
		{
			executor.shutdownNow();
		}
	}

	@Test
	void unique_keepsFormatAndLength()
	{
		assertThat(generateNames()).allSatisfy(name -> {
			assertThat(name.length()).isLessThanOrEqualTo(MAX_LENGTH);
			assertThat(Instant.parse(name)).isNotNull();
		});
		assertThat(ValueAndName.unique("prefix").getName()).startsWith("prefix_");
	}
}
