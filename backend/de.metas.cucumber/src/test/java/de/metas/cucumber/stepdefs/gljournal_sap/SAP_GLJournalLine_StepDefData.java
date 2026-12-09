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

package de.metas.cucumber.stepdefs.gljournal_sap;

import de.metas.acct.gljournal_sap.SAPGLJournalLineId;
import de.metas.acct.model.I_SAP_GLJournalLine;
import de.metas.cucumber.stepdefs.StepDefData;
import de.metas.cucumber.stepdefs.StepDefDataGetIdAware;
import lombok.NonNull;

/**
 * Stores {@link I_SAP_GLJournalLine} (SAP GL journal lines) by identifier; the identifier is given in the {@code Identifier} column of
 * {@code metasfresh contains SAP_GLJournalLines:}.
 */
public class SAP_GLJournalLine_StepDefData extends StepDefData<I_SAP_GLJournalLine>
		implements StepDefDataGetIdAware<SAPGLJournalLineId, I_SAP_GLJournalLine>
{
	public SAP_GLJournalLine_StepDefData()
	{
		super(I_SAP_GLJournalLine.class);
	}

	@Override
	public SAPGLJournalLineId extractIdFromRecord(@NonNull final I_SAP_GLJournalLine record)
	{
		return SAPGLJournalLineId.ofRepoId(record.getSAP_GLJournal_ID(), record.getSAP_GLJournalLine_ID());
	}
}
