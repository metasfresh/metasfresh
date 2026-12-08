/*
 * #%L
 * de.metas.swat.webui
 * %%
 * Copyright (C) 2024 metas GmbH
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


package de.metas.archive.process;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class SkippedDocumentNosFormatterTest
{
	private static List<String> nos(final int n)
	{
		return IntStream.rangeClosed(1, n).mapToObj(number -> "D" + number).collect(Collectors.toList());
	}

	private static String first10()
	{
		return "D1, D2, D3, D4, D5, D6, D7, D8, D9, D10";
	}

	@Test
	void none()
	{
		assertEquals("", SkippedDocumentNosFormatter.formatCapped(ImmutableList.of(), 0));
	}

	@Test
	void one()
	{
		assertEquals("D1", SkippedDocumentNosFormatter.formatCapped(nos(1), 1));
	}

	@Test
	void exactlyTen_noEllipsis()
	{
		assertEquals(first10(), SkippedDocumentNosFormatter.formatCapped(nos(10), 10));
	}

	@Test
	void eleven_capped()
	{
		assertEquals(first10() + ", …", SkippedDocumentNosFormatter.formatCapped(nos(11), 11));
	}

	@Test
	void thousand_capped()
	{
		assertEquals(first10() + ", …", SkippedDocumentNosFormatter.formatCapped(new ArrayList<>(nos(1000)), 1000));
	}

	@Test
	void endingFollowsSkippedCount_notNumberOfNames()
	{
		assertEquals("D1, D2, …", SkippedDocumentNosFormatter.formatCapped(nos(2), 11));
	}
}
