package de.metas.acct.gljournal_sap.interceptor;

import de.metas.acct.gljournal_sap.model.I_SAP_GLJournalLine;
import de.metas.acct.gljournal_sap.service.SAPGLJournalService;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class SAP_GLJournalLineInterceptorTest
{
	private SAPGLJournalService glJournalService;
	private SAP_GLJournalLine interceptor;
	private I_SAP_GLJournalLine record;

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();
		glJournalService = mock(SAPGLJournalService.class);
		interceptor = new SAP_GLJournalLine(glJournalService);

		record = newInstance(I_SAP_GLJournalLine.class);
		record.setC_Tax_ID(1);
		saveRecord(record);
	}

	@Test
	void beforeChange_taxChanged_taxSOPOTypeNotChanged_suggestsTaxSOPOType()
	{
		record.setC_Tax_ID(2);

		interceptor.beforeChange_updateTaxSOPOType(record);

		verify(glJournalService).updateTaxSOPOType(record);
	}

	@Test
	void beforeChange_taxAndTaxSOPOTypeChangedTogether_keepsTheExplicitTaxSOPOType()
	{
		record.setC_Tax_ID(2);
		record.setTaxSOPOType("S");

		interceptor.beforeChange_updateTaxSOPOType(record);

		verify(glJournalService, never()).updateTaxSOPOType(any());
	}
}
