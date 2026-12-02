package de.metas.document.archive.interceptor;

import de.metas.bpartner.service.IBPartnerBL;
import de.metas.bpartner.service.impl.BPartnerBL;
import de.metas.document.archive.api.impl.DocOutboundService;
import de.metas.document.archive.mailrecipient.DocOutBoundRecipientService;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
import de.metas.order.impl.OrderEmailPropagationSysConfigRepository;
import de.metas.user.UserRepository;
import de.metas.util.Services;
import org.adempiere.ad.table.api.IADTableDAO;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_SysConfig;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_Invoice;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

class C_Doc_Outbound_LogTest
{
	private C_Doc_Outbound_Log interceptor;
	private I_C_BPartner bpartner;
	private I_C_Invoice invoice;

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();

		final BPartnerBL bpartnerBL = new BPartnerBL(new UserRepository());
		Services.registerService(IBPartnerBL.class, bpartnerBL);

		final OrderEmailPropagationSysConfigRepository propagationRepo = new OrderEmailPropagationSysConfigRepository(Services.get(ISysConfigBL.class));
		interceptor = new C_Doc_Outbound_Log(
				new DocOutBoundRecipientService(bpartnerBL),
				propagationRepo,
				DocOutboundService.newInstanceForUnitTesting());

		final I_AD_SysConfig sysConfig = newInstance(I_AD_SysConfig.class);
		sysConfig.setName(OrderEmailPropagationSysConfigRepository.SYS_CONFIG_C_Order_Email_Propagation);
		sysConfig.setValue(I_C_Doc_Outbound_Log.Table_Name);
		saveRecord(sysConfig);

		bpartner = newInstance(I_C_BPartner.class);
		saveRecord(bpartner);

		invoice = newInstance(I_C_Invoice.class);
		invoice.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		saveRecord(invoice);
	}

	private I_AD_User createContact(final String name, final boolean active)
	{
		final I_AD_User user = newInstance(I_AD_User.class);
		user.setName(name);
		user.setEMail(name + "@contact.test");
		user.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		user.setIsActive(active);
		saveRecord(user);
		return user;
	}

	private I_C_Doc_Outbound_Log createLog(final I_AD_User recipient)
	{
		final I_C_Doc_Outbound_Log log = newInstance(I_C_Doc_Outbound_Log.class);
		log.setAD_Table_ID(Services.get(IADTableDAO.class).retrieveTableId(I_C_Invoice.Table_Name));
		log.setRecord_ID(invoice.getC_Invoice_ID());
		log.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		log.setCurrentEMailRecipient_ID(recipient.getAD_User_ID());
		return log;
	}

	@Test
	void recipientChanged_documentEMailOfInactiveContact_usesRecipientEMail()
	{
		createContact("inactiveContact", false);
		final I_AD_User active = createContact("activeContact", true);
		invoice.setEMail("inactiveContact@contact.test");
		saveRecord(invoice);
		final I_C_Doc_Outbound_Log log = createLog(active);

		interceptor.updateFromRecipientId(log);

		assertThat(log.getCurrentEMailAddress()).isEqualTo("activeContact@contact.test");
	}

	@Test
	void recipientChanged_documentEMailUnknown_usesDocumentEMail()
	{
		final I_AD_User active = createContact("activeContact", true);
		invoice.setEMail("someone.else@elsewhere.test");
		saveRecord(invoice);
		final I_C_Doc_Outbound_Log log = createLog(active);

		interceptor.updateFromRecipientId(log);

		assertThat(log.getCurrentEMailAddress()).isEqualTo("someone.else@elsewhere.test");
	}
}
