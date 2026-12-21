/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2022 metas GmbH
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

package de.metas.cucumber.stepdefs.docoutbound;

import de.metas.cucumber.stepdefs.AD_User_StepDefData;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.dunning.C_DunningDoc_StepDefData;
import de.metas.cucumber.stepdefs.invoice.C_Invoice_StepDefData;
import de.metas.cucumber.stepdefs.order.C_Order_StepDefData;
import de.metas.cucumber.stepdefs.ordercheckup.C_Order_MFGWarehouse_Report_StepDefData;
import de.metas.cucumber.stepdefs.shipment.M_InOut_StepDefData;
import de.metas.document.archive.api.IDocOutboundDAO;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log_Line;
import de.metas.dunning.model.I_C_DunningDoc;
import de.metas.fresh.model.I_C_Order_MFGWarehouse_Report;
import de.metas.printing.PrintOutputFacade;
import de.metas.printing.api.IPrintingQueueBL;
import de.metas.printing.api.impl.PrintArchiveParameters;
import de.metas.printing.model.I_AD_Archive;
import de.metas.util.Check;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import org.compiere.model.I_C_Invoice;
import io.cucumber.java.en.And;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.archive.ArchiveId;
import org.adempiere.archive.api.IArchiveDAO;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_AD_Table;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_DocType;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_InOut;

import static de.metas.document.archive.model.I_C_Doc_Outbound_Log.COLUMNNAME_AD_Table_ID;
import static de.metas.document.archive.model.I_C_Doc_Outbound_Log.COLUMNNAME_C_BPartner_ID;
import static de.metas.document.archive.model.I_C_Doc_Outbound_Log.COLUMNNAME_Record_ID;
import static de.metas.document.archive.model.I_C_Doc_Outbound_Log_Line.COLUMNNAME_C_Doc_Outbound_Log_Line_ID;
import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.assertj.core.api.Assertions.assertThat;

@RequiredArgsConstructor
public class C_Doc_Outbound_Log_StepDef
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IDocOutboundDAO docOutboundDAO = Services.get(IDocOutboundDAO.class);
	private final IArchiveDAO archiveDAO = Services.get(IArchiveDAO.class);
	private final IPrintingQueueBL printingQueueBL = Services.get(IPrintingQueueBL.class);
	private final PrintOutputFacade printOutputFacade = SpringContextHolder.instance.getBean(PrintOutputFacade.class);

	@NonNull private final C_Doc_Outbound_Log_StepDefData docOutboundLogTable;
	@NonNull private final C_Doc_Outbound_Log_Line_StepDefData docOutboundLogLineTable;
	@NonNull private final C_BPartner_StepDefData bpartnerTable;
	@NonNull private final C_Order_StepDefData orderTable;
	@NonNull private final C_Invoice_StepDefData invoiceTable;
	@NonNull private final M_InOut_StepDefData inOutTable;
	@NonNull private final C_Order_MFGWarehouse_Report_StepDefData mfgWarehouseReportTable;
	@NonNull private final C_DunningDoc_StepDefData dunningDocTable;
	@NonNull private final AD_User_StepDefData userTable;

	/**
	 * Waits until the C_Doc_Outbound_Log of the given document exists, registers it and validates it.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>C_Doc_Outbound_Log_ID</b> — (required, identifier) alias to register in C_Doc_Outbound_Log_StepDefData<br>
	 * <b>Record_ID</b> — (required, identifier-ref) the document, resolved against the table given by <b>AD_Table.Name</b><br>
	 * <b>AD_Table.Name</b> — (required) one of C_Order, C_Invoice, M_InOut, C_Order_MFGWarehouse_Report, C_DunningDoc<br>
	 * <b>CurrentEMailAddress</b> — (optional) expected current e-mail address<br>
	 * <b>CurrentEMailRecipient_ID</b> — (optional, identifier-ref) expected current e-mail recipient, an AD_User alias<br>
	 * <b>C_BPartner_ID</b> — (optional, identifier-ref) expected business partner<br>
	 * <b>DocBaseType</b> — (optional) expected doc base type of the log's doc type<br>
	 * <b>DocStatus</b> — (optional) expected doc status
	 * @cucumber.depends StepDefData: C_Order_StepDefData, C_Invoice_StepDefData, M_InOut_StepDefData, C_Order_MFGWarehouse_Report_StepDefData, C_DunningDoc_StepDefData, C_BPartner_StepDefData, AD_User_StepDefData
	 * @cucumber.example <pre>
	 * And after not more than 60s validate C_Doc_Outbound_Log:
	 *   | C_Doc_Outbound_Log_ID.Identifier | Record_ID.Identifier | AD_Table.Name | CurrentEMailRecipient_ID.Identifier |
	 *   | invoiceLog                       | invoice              | C_Invoice     | contactB_active                     |
	 * </pre>
	 */
	@And("^after not more than (.*)s validate C_Doc_Outbound_Log:$")
	public void validate_C_Doc_Outbound_Log(final int timeoutSec, @NonNull final DataTable dataTable) throws InterruptedException
	{
		DataTableRows.of(dataTable).forEach(row -> {
			StepDefUtil.tryAndWait(timeoutSec, 500, () -> retrieveDocOutboundLog(row));

			validateDocOutboundLog(row);
		});
	}

	/**
	 * Validates the C_Doc_Outbound_Log_Line of a registered C_Doc_Outbound_Log and registers it.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>C_Doc_Outbound_Log_ID</b> — (required, identifier-ref) alias from C_Doc_Outbound_Log_StepDefData<br>
	 * <b>C_Doc_Outbound_Log_Line_ID</b> — (required, identifier) alias to register in C_Doc_Outbound_Log_Line_StepDefData<br>
	 * <b>Record_ID</b> — (required, identifier-ref) the document, resolved against the table given by <b>AD_Table.Name</b><br>
	 * <b>AD_Table.Name</b> — (required) one of C_Order, C_Invoice, M_InOut, C_Order_MFGWarehouse_Report, C_DunningDoc<br>
	 * <b>DocBaseType</b> — (optional) expected doc base type<br>
	 * <b>DocStatus</b> — (optional) expected doc status
	 * @cucumber.depends StepDefData: C_Doc_Outbound_Log_StepDefData
	 * @cucumber.example <pre>
	 * And validate C_Doc_Outbound_Log_Line:
	 *   | C_Doc_Outbound_Log_ID.Identifier | C_Doc_Outbound_Log_Line_ID.Identifier | Record_ID.Identifier | AD_Table.Name | DocStatus |
	 *   | invoiceLog                       | invoiceLogLine                        | invoice              | C_Invoice     | CO        |
	 * </pre>
	 */
	@And("validate C_Doc_Outbound_Log_Line:")
	public void validate_C_Doc_Outbound_Log_Line(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final StepDefDataIdentifier docOutboundIdentifier = row.getAsIdentifier(I_C_Doc_Outbound_Log_Line.COLUMNNAME_C_Doc_Outbound_Log_ID);
			final I_C_Doc_Outbound_Log docOutboundLog = docOutboundLogTable.get(docOutboundIdentifier);
			assertThat(docOutboundLog).isNotNull();

			final I_C_Doc_Outbound_Log_Line docOutboundLogLine = queryBL.createQueryBuilder(I_C_Doc_Outbound_Log_Line.class)
					.addEqualsFilter(I_C_Doc_Outbound_Log_Line.COLUMN_C_Doc_Outbound_Log_ID, docOutboundLog.getC_Doc_Outbound_Log_ID())
					.create()
					.firstOnlyNotNull(I_C_Doc_Outbound_Log_Line.class);
			assertThat(docOutboundLogLine).isNotNull();

			final TableRecordReference recordReference = getTableRecordReference(row);

			assertThat(docOutboundLogLine.getRecord_ID()).isEqualTo(recordReference.getRecord_ID());
			assertThat(docOutboundLogLine.getAD_Table_ID()).isEqualTo(recordReference.getAD_Table_ID());

			row.getAsOptionalString(I_C_DocType.COLUMNNAME_DocBaseType)
					.filter(Check::isNotBlank)
					.ifPresent(docBaseType -> {
						final I_C_DocType docType = load(docOutboundLogLine.getC_DocType_ID(), I_C_DocType.class);
						assertThat(docType.getDocBaseType()).isEqualTo(docBaseType);
					});

			row.getAsOptionalString(I_C_Doc_Outbound_Log_Line.COLUMNNAME_DocStatus)
					.filter(Check::isNotBlank)
					.ifPresent(docStatus -> assertThat(docOutboundLogLine.getDocStatus()).isEqualTo(docStatus));

			row.getAsIdentifier(COLUMNNAME_C_Doc_Outbound_Log_Line_ID).putOrReplace(docOutboundLogLineTable, docOutboundLogLine);
		});
	}

	private void validateDocOutboundLog(@NonNull final DataTableRow row)
	{
		final I_C_Doc_Outbound_Log docOutboundLog = docOutboundLogTable.get(row.getAsIdentifier(I_C_Doc_Outbound_Log.COLUMNNAME_C_Doc_Outbound_Log_ID));

		row.getAsOptionalString(I_C_Doc_Outbound_Log.COLUMNNAME_CurrentEMailAddress)
				.filter(Check::isNotBlank)
				.ifPresent(currentEmailAddress -> assertThat(docOutboundLog.getCurrentEMailAddress()).isEqualTo(currentEmailAddress));

		row.getAsOptionalIdentifier(I_C_Doc_Outbound_Log.COLUMNNAME_CurrentEMailRecipient_ID)
				.ifPresent(recipientIdentifier -> {
					final I_AD_User expectedRecipient = userTable.get(recipientIdentifier);
					assertThat(docOutboundLog.getCurrentEMailRecipient_ID())
							.as("CurrentEMailRecipient_ID")
							.isEqualTo(expectedRecipient.getAD_User_ID());
				});

		row.getAsOptionalIdentifier(COLUMNNAME_C_BPartner_ID)
				.ifPresent(bpIdentifier -> {
					final I_C_BPartner bPartner = bpartnerTable.get(bpIdentifier);
					assertThat(bPartner).isNotNull();

					assertThat(docOutboundLog.getC_BPartner_ID()).isEqualTo(bPartner.getC_BPartner_ID());
				});

		row.getAsOptionalString(I_C_DocType.COLUMNNAME_DocBaseType)
				.filter(Check::isNotBlank)
				.ifPresent(docBaseType -> {
					final I_C_DocType docType = load(docOutboundLog.getC_DocType_ID(), I_C_DocType.class);
					assertThat(docType.getDocBaseType()).isEqualTo(docBaseType);
				});

		row.getAsOptionalString(I_C_Doc_Outbound_Log.COLUMNNAME_DocStatus)
				.filter(Check::isNotBlank)
				.ifPresent(docStatus -> assertThat(docOutboundLog.getDocStatus()).isEqualTo(docStatus));
	}

	@NonNull
	private TableRecordReference getTableRecordReference(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier recordIdentifier = row.getAsIdentifier(COLUMNNAME_Record_ID);
		final String tableName = row.getAsString(I_AD_Table.Table_Name + "." + I_AD_Table.COLUMNNAME_Name);

		if (I_C_Order.Table_Name.equals(tableName))
		{
			final I_C_Order order = orderTable.get(recordIdentifier);
			assertThat(order).isNotNull();

			return TableRecordReference.of(order);
		}
		else if (I_C_Invoice.Table_Name.equals(tableName))
		{
			final I_C_Invoice invoice = invoiceTable.get(recordIdentifier);
			assertThat(invoice).isNotNull();

			return TableRecordReference.of(invoice);
		}
		else if (I_M_InOut.Table_Name.equals(tableName))
		{
			final I_M_InOut inOut = inOutTable.get(recordIdentifier);
			assertThat(inOut).isNotNull();

			return TableRecordReference.of(inOut);
		}
		else if (I_C_Order_MFGWarehouse_Report.Table_Name.equals(tableName))
		{
			final I_C_Order_MFGWarehouse_Report report = mfgWarehouseReportTable.get(recordIdentifier);
			assertThat(report).isNotNull();

			return TableRecordReference.of(report);
		}
		else if (I_C_DunningDoc.Table_Name.equals(tableName))
		{
			final I_C_DunningDoc dunningDoc = dunningDocTable.get(recordIdentifier);
			assertThat(dunningDoc).isNotNull();

			return TableRecordReference.of(dunningDoc);
		}
		else
		{
			throw new AdempiereException("Unhandled tableName")
					.appendParametersToMessage()
					.setParameter("TableName", tableName);
		}
	}

	/**
	 * Mirrors a manual "reprint" action on a {@code C_Doc_Outbound_Log} record (e.g. from the Outgoing Documents
	 * window) at the level of the printing-queue gate: it (re-)asks {@link IPrintingQueueBL#printArchive} whether a
	 * {@code C_Printing_Queue} item should be created for the underlying {@code AD_Archive}, using the same
	 * enqueue-only parameters the {@code AD_Archive} model validator's automatic auto-print trigger uses (see
	 * {@code de.metas.printing.model.validator.AD_Archive#printArchive}). The archive is loaded fresh from the DB
	 * -- as any manual reprint action would -- so it never carries the transient suppress-auto-print attribute
	 * that only lives on the in-memory instance that originally created the archive: this is what proves a
	 * (re-)enqueue attempt is never permanently suppressed, drop-ship or not.
	 * <p>
	 * dev-note: deliberately does NOT invoke the real {@code C_Doc_Outbound_Log_PrintSelected} process (the actual
	 * "Print" button), because that process also forces the downstream physical-print job to run synchronously --
	 * a different, unrelated concern (print-dispatch / printer-hardware routing) that needs its own test setup and
	 * is out of scope for a printing-queue-gate check.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And the doc outbound log identified by shipmentOutboundLog is reprinted
	 * </pre>
	 */
	@And("the doc outbound log identified by {string} is reprinted")
	public void the_doc_outbound_log_is_reprinted(@NonNull final String docOutboundLogIdentifier)
	{
		final I_C_Doc_Outbound_Log docOutboundLog = docOutboundLogTable.get(docOutboundLogIdentifier);
		assertThat(docOutboundLog).isNotNull();

		final I_C_Doc_Outbound_Log_Line logLine = docOutboundDAO.retrieveCurrentPDFArchiveLogLineOrNull(docOutboundLog);
		assertThat(logLine).isNotNull();
		assertThat(logLine.getAD_Archive_ID()).isGreaterThan(0);

		final I_AD_Archive archive = archiveDAO.retrieveArchive(ArchiveId.ofRepoId(logLine.getAD_Archive_ID()), I_AD_Archive.class);
		assertThat(archive).isNotNull();

		final PrintArchiveParameters printArchiveParameters = PrintArchiveParameters.builder()
				.archive(archive)
				.printOutputFacade(printOutputFacade)
				.enforceEnqueueToPrintQueue(false)
				.build();

		printingQueueBL.printArchive(printArchiveParameters);
	}

	private boolean retrieveDocOutboundLog(@NonNull final DataTableRow row)
	{
		final TableRecordReference recordReference = getTableRecordReference(row);

		final I_C_Doc_Outbound_Log docOutboundLog = queryBL.createQueryBuilder(I_C_Doc_Outbound_Log.class)
				.addEqualsFilter(COLUMNNAME_Record_ID, recordReference.getRecord_ID())
				.addEqualsFilter(COLUMNNAME_AD_Table_ID, recordReference.getAD_Table_ID())
				.create()
				.firstOnlyOrNull(I_C_Doc_Outbound_Log.class);

		if (docOutboundLog == null)
		{
			return false;
		}

		row.getAsIdentifier(I_C_Doc_Outbound_Log.COLUMNNAME_C_Doc_Outbound_Log_ID).putOrReplace(docOutboundLogTable, docOutboundLog);
		return true;
	}
}
