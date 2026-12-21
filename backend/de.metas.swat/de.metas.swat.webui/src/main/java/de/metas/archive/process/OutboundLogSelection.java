/*
 * #%L
 * de.metas.swat.webui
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

package de.metas.archive.process;

import com.google.common.collect.ImmutableList;
import de.metas.document.archive.DocOutboundLogId;
import de.metas.document.archive.api.IDocOutboundDAO;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
import de.metas.ui.web.view.IView;
import de.metas.ui.web.view.IViewRow;
import de.metas.ui.web.window.datatypes.DocumentIdsSelection;
import de.metas.ui.web.window.model.DocumentQueryOrderByList;
import de.metas.util.StreamUtils;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.adempiere.ad.dao.QueryLimit;

import java.util.stream.Stream;

/**
 * Streams the {@code C_Doc_Outbound_Log} records a view process runs on: the selected rows,
 * or, for "select all", every row of the view in the view's order, loaded {@value #CHUNK_SIZE} at a time.
 */
@UtilityClass
class OutboundLogSelection
{
	private static final int CHUNK_SIZE = 500;

	@NonNull
	static Stream<I_C_Doc_Outbound_Log> streamLogs(
			@NonNull final IView view,
			@NonNull final DocumentIdsSelection selectedRowIds,
			@NonNull final DocumentQueryOrderByList viewOrderBys,
			@NonNull final IDocOutboundDAO docOutboundDAO)
	{
		if (selectedRowIds.isEmpty())
		{
			return Stream.empty(); // shall not happen
		}
		else if (selectedRowIds.isAll())
		{
			final Stream<? extends IViewRow> rows = view.streamByIds(selectedRowIds, viewOrderBys, QueryLimit.NO_LIMIT);
			return StreamUtils.dice(rows, CHUNK_SIZE)
					.flatMap(chunk -> docOutboundDAO.streamByIdsInOrder(chunk.stream()
							.map(row -> row.getId().toId(DocOutboundLogId::ofRepoId))
							.collect(ImmutableList.toImmutableList())));
		}
		else
		{
			return docOutboundDAO.streamByIdsInOrder(selectedRowIds.toIdsList(DocOutboundLogId::ofRepoId));
		}
	}
}
