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

import lombok.NonNull;

import java.util.List;

/**
 * Formats the (potentially long) list of skipped document numbers for a user message.
 */
final class SkippedDocumentNosFormatter
{
	private static final int MAX_SHOWN = 10;

	private SkippedDocumentNosFormatter() {}

	/**
	 * @param skippedCount number of ALL skipped rows (also those without a document number); decides the ending ", …"
	 */
	static String formatCapped(@NonNull final List<String> documentNosInSelectionOrder, final int skippedCount)
	{
		final String shown = String.join(", ", documentNosInSelectionOrder.subList(0, Math.min(MAX_SHOWN, documentNosInSelectionOrder.size())));
		return skippedCount > MAX_SHOWN ? shown + ", …" : shown;
	}
}
