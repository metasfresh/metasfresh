package de.metas.edi.api.impl;

import de.metas.document.DocBaseType;
import de.metas.document.engine.DocStatus;
import de.metas.edi.model.I_C_Invoice;
import de.metas.esb.edi.model.I_C_BPartner_EDI_Setting;
import de.metas.edi.api.EDIExportStatus;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_DocType;
import org.compiere.model.X_C_DocType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import javax.annotation.Nullable;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EDIDocumentBL_updateEdiExportStatus_Invoice_Test
{
	private EDIDocumentBL ediDocumentBL;
	private I_C_BPartner_Location ediInvoicRecipientLocation;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		ediDocumentBL = EDIDocumentBL.newInstanceForUnitTesting();

		final I_C_BPartner bpartner = newInstance(I_C_BPartner.class);
		bpartner.setValue("EDICustomer");
		bpartner.setName("EDICustomer");
		saveRecord(bpartner);

		ediInvoicRecipientLocation = newInstance(I_C_BPartner_Location.class);
		ediInvoicRecipientLocation.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		saveRecord(ediInvoicRecipientLocation);

		final I_C_BPartner_EDI_Setting setting = newInstance(I_C_BPartner_EDI_Setting.class);
		setting.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		setting.setIsEdiDesadvRecipient(false);
		setting.setEdiDESADVSendingMode("R");
		setting.setIsEdiInvoicRecipient(true);
		setting.setEdiINVOICSendingMode("R");
		saveRecord(setting);
	}

	@Test
	void salesInvoice_ofEdiInvoicRecipient_isNotDontSend()
	{
		final I_C_Invoice invoice = completedSalesInvoice(docType(DocBaseType.SalesInvoice, null));

		ediDocumentBL.updateEdiExportStatus(invoice);

		assertThat(invoice.getEDI_ExportStatus()).isNotEqualTo(EDIExportStatus.DontSend.getCode());
	}

	@Test
	void paymentBonusCreditMemo_ofEdiInvoicRecipient_isDontSend()
	{
		final I_C_Invoice invoice = completedSalesInvoice(docType(DocBaseType.SalesCreditMemo, X_C_DocType.DOCSUBTYPE_PaymentBonusCreditMemo));

		ediDocumentBL.updateEdiExportStatus(invoice);

		assertThat(invoice.getEDI_ExportStatus()).isEqualTo(EDIExportStatus.DontSend.getCode());
	}

	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	void invoiceWithoutBPartner_isDontSend(final boolean isSOTrx)
	{
		final I_C_Invoice invoice = completedSalesInvoice(docType(DocBaseType.SalesInvoice, null));
		invoice.setIsSOTrx(isSOTrx);
		invoice.setDocStatus(DocStatus.Drafted.getCode());
		invoice.setEDI_ExportStatus(EDIExportStatus.Pending.getCode());
		invoice.setC_BPartner_ID(0);
		invoice.setC_BPartner_Location_ID(0);

		ediDocumentBL.updateEdiExportStatus(invoice);

		assertThat(invoice.getEDI_ExportStatus()).isEqualTo(EDIExportStatus.DontSend.getCode());
	}

	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	void invoiceWithoutBPartnerLocation_isDontSend(final boolean isSOTrx)
	{
		final I_C_Invoice invoice = completedSalesInvoice(docType(DocBaseType.SalesInvoice, null));
		invoice.setIsSOTrx(isSOTrx);
		invoice.setDocStatus(DocStatus.Drafted.getCode());
		invoice.setC_BPartner_Location_ID(0);

		ediDocumentBL.updateEdiExportStatus(invoice);

		assertThat(invoice.getEDI_ExportStatus()).isEqualTo(EDIExportStatus.DontSend.getCode());
	}

	@Test
	void salesInvoice_bpartnerClearedAndSetAgain_isNotDontSend()
	{
		final I_C_Invoice invoice = completedSalesInvoice(docType(DocBaseType.SalesInvoice, null));
		invoice.setC_BPartner_ID(0);
		invoice.setC_BPartner_Location_ID(0);
		ediDocumentBL.updateEdiExportStatus(invoice);
		assertThat(invoice.getEDI_ExportStatus()).isEqualTo(EDIExportStatus.DontSend.getCode());

		invoice.setC_BPartner_ID(ediInvoicRecipientLocation.getC_BPartner_ID());
		invoice.setC_BPartner_Location_ID(ediInvoicRecipientLocation.getC_BPartner_Location_ID());
		ediDocumentBL.updateEdiExportStatus(invoice);

		assertThat(invoice.getEDI_ExportStatus()).isNotEqualTo(EDIExportStatus.DontSend.getCode());
	}

	@ParameterizedTest
	@EnumSource(value = EDIExportStatus.class, names = { "Enqueued", "SendingStarted", "Sent" })
	void invoiceWithoutBPartner_exportInProgressOrSent_keepsStatus(final EDIExportStatus ediExportStatus)
	{
		final I_C_Invoice invoice = completedSalesInvoice(docType(DocBaseType.SalesInvoice, null));
		invoice.setEDI_ExportStatus(ediExportStatus.getCode());
		invoice.setC_BPartner_ID(0);
		invoice.setC_BPartner_Location_ID(0);

		assertThatThrownBy(() -> ediDocumentBL.updateEdiExportStatus(invoice))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("EdiExportStatus can't be changed");

		assertThat(invoice.getEDI_ExportStatus()).isEqualTo(ediExportStatus.getCode());
	}

	private I_C_DocType docType(@SuppressWarnings("SameParameterValue") final DocBaseType docBaseType, @Nullable final String docSubType)
	{
		final I_C_DocType docType = newInstance(I_C_DocType.class);
		docType.setDocBaseType(docBaseType.getCode());
		docType.setDocSubType(docSubType);
		docType.setIsSOTrx(true);
		saveRecord(docType);
		return docType;
	}

	private I_C_Invoice completedSalesInvoice(final I_C_DocType docType)
	{
		final I_C_Invoice invoice = newInstance(I_C_Invoice.class);
		invoice.setC_BPartner_ID(ediInvoicRecipientLocation.getC_BPartner_ID());
		invoice.setC_BPartner_Location_ID(ediInvoicRecipientLocation.getC_BPartner_Location_ID());
		invoice.setIsSOTrx(true);
		invoice.setC_DocType_ID(docType.getC_DocType_ID());
		invoice.setC_DocTypeTarget_ID(docType.getC_DocType_ID());
		invoice.setDocStatus(DocStatus.Completed.getCode());
		return invoice;
	}
}
