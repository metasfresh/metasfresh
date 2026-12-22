package de.metas.acct.gljournal_sap.model;

import de.metas.acct.model.I_SAP_GLJournal;

/**
 * Adds the header model getter to the generated {@link de.metas.acct.model.I_SAP_GLJournalLine}.
 * <p>
 * The model generator emits no FK model getters for tables created after {@code M_Picking_Job} ({@code ModelInterfaceGenerator}),
 * so this getter is declared here. The model wrappers resolve it by its name, like a generated one.
 * In the webui, {@code SAP_GLJournal_ID} is the parent link, so the getter returns the header tab's in-memory Document.
 */
public interface I_SAP_GLJournalLine extends de.metas.acct.model.I_SAP_GLJournalLine
{
	I_SAP_GLJournal getSAP_GLJournal();
}
