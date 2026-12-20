package org.eevolution.process;

/*
 * #%L
 * de.metas.manufacturing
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

import de.metas.process.IProcessPrecondition;
import de.metas.process.IProcessPreconditionsContext;
import de.metas.process.JavaProcess;
import de.metas.process.ProcessPreconditionsResolution;
import de.metas.util.Services;
import lombok.NonNull;
import org.eevolution.api.IPPOrderBL;
import org.eevolution.api.PPOrderId;
import org.eevolution.model.I_PP_Order;

/**
 * «Wieder für Produktion freigeben»: sets a completed (not closed) manufacturing order whose planning is complete back to planning, so it
 * is offered again in mobile manufacturing and accepts further issues and receipts. Its own process, so that it can be granted to a role
 * on its own; the «Produzieren» dialog does not offer complete back to planning.
 */
public class PP_Order_ReleaseForProductionAgain extends JavaProcess implements IProcessPrecondition
{
	private final IPPOrderBL ppOrderBL = Services.get(IPPOrderBL.class);

	@Override
	public ProcessPreconditionsResolution checkPreconditionsApplicable(@NonNull final IProcessPreconditionsContext context)
	{
		if (context.isNoSelection())
		{
			return ProcessPreconditionsResolution.rejectBecauseNoSelection();
		}
		if (!context.isSingleSelection())
		{
			return ProcessPreconditionsResolution.rejectBecauseNotSingleSelection();
		}

		final I_PP_Order ppOrder = ppOrderBL.getById(PPOrderId.ofRepoId(context.getSingleSelectedRecordId()));
		if (!ppOrderBL.canReleaseForProductionAgain(ppOrder))
		{
			return ProcessPreconditionsResolution.rejectWithInternalReason("only for a completed order whose planning is complete");
		}

		return ProcessPreconditionsResolution.accept();
	}

	@Override
	protected String doIt()
	{
		ppOrderBL.releaseForProductionAgain(PPOrderId.ofRepoId(getRecord_ID()));
		return MSG_OK;
	}
}
