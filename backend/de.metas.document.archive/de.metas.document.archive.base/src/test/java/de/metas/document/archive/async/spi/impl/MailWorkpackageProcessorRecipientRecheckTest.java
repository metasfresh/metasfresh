package de.metas.document.archive.async.spi.impl;

import com.google.common.collect.ImmutableList;
import de.metas.async.model.I_C_Queue_Element;
import de.metas.async.model.I_C_Queue_WorkPackage;
import de.metas.async.spi.IWorkpackageProcessor.Result;
import de.metas.attachments.AttachmentEntryService;
import de.metas.bpartner.service.IBPartnerBL;
import de.metas.bpartner.service.impl.BPartnerBL;
import de.metas.document.archive.api.ArchiveFileNameService;
import de.metas.document.archive.api.impl.DocOutboundService;
import de.metas.document.archive.interceptor.C_Doc_Outbound_Log;
import de.metas.document.archive.mailrecipient.DocOutBoundRecipientService;
import de.metas.document.archive.mailrecipient.DocOutboundLogMailRecipientRegistry;
import de.metas.document.archive.mailrecipient.DocOutboundLogRecipientRecheckService;
import de.metas.document.archive.mailrecipient.impl.InvoiceDocOutboundLogMailRecipientProvider;
import de.metas.document.archive.mailrecipient.impl.OrderDocOutboundLogMailRecipientProvider;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log_Line;
import de.metas.document.archive.notification.delay.DocOutboundNotificationDelayService;
import de.metas.email.EMail;
import de.metas.email.EMailSentStatus;
import de.metas.email.MailService;
import de.metas.email.mailboxes.MailboxRepository;
import de.metas.email.mailboxes.MailboxType;
import de.metas.email.sender.MailSender;
import de.metas.email.templates.MailTemplateRepository;
import de.metas.letter.BoilerPlateRepository;
import de.metas.order.impl.OrderEmailPropagationSysConfigRepository;
import de.metas.user.UserRepository;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.modelvalidator.IModelInterceptorRegistry;
import org.adempiere.ad.table.api.IADTableDAO;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_AD_Archive;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Invoice;
import org.compiere.model.I_C_Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies that {@link MailWorkpackageProcessor} re-checks the recipients of a {@link I_C_Doc_Outbound_Log} right before sending.
 * <p>
 * The not-mailed paths run through {@code processWorkPackage}. The mailed outcome is verified via {@code isSendable},
 * because the actual send path loads a DB-backed PO (see {@code createEvaluationContext}) and can't run without a database.
 */
class MailWorkpackageProcessorRecipientRecheckTest
{
	private final RecordingMailSender recordingSender = new RecordingMailSender();

	private I_C_BPartner bpartner;
	private I_C_BPartner_Location location;
	private I_C_Invoice invoice;

	private MailWorkpackageProcessor processor;

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();

		final BPartnerBL bpartnerBL = new BPartnerBL(new UserRepository());
		Services.registerService(IBPartnerBL.class, bpartnerBL);

		final DocOutBoundRecipientService recipientService = new DocOutBoundRecipientService(bpartnerBL);
		final OrderEmailPropagationSysConfigRepository propagationRepo = new OrderEmailPropagationSysConfigRepository(Services.get(ISysConfigBL.class));

		final DocOutboundLogMailRecipientRegistry registry = new DocOutboundLogMailRecipientRegistry(Optional.of(ImmutableList.of(
				new InvoiceDocOutboundLogMailRecipientProvider(recipientService, propagationRepo, bpartnerBL),
				new OrderDocOutboundLogMailRecipientProvider(recipientService, bpartnerBL, propagationRepo))));

		Services.get(IModelInterceptorRegistry.class).addModelInterceptor(
				new C_Doc_Outbound_Log(recipientService, propagationRepo, DocOutboundService.newInstanceForUnitTesting()));

		SpringContextHolder.registerJUnitBean(ArchiveFileNameService.newInstanceForUnitTesting());
		SpringContextHolder.registerJUnitBean(new MailService(new MailboxRepository(), new MailTemplateRepository(), ImmutableList.of(recordingSender)));
		SpringContextHolder.registerJUnitBean(new BoilerPlateRepository());
		SpringContextHolder.registerJUnitBean(recipientService);
		SpringContextHolder.registerJUnitBean(AttachmentEntryService.createInstanceForUnitTesting());
		SpringContextHolder.registerJUnitBean(new DocOutboundNotificationDelayService(Optional.empty()));
		SpringContextHolder.registerJUnitBean(new DocOutboundLogRecipientRecheckService(registry, recipientService, bpartnerBL));

		processor = new MailWorkpackageProcessor();

		bpartner = newInstance(I_C_BPartner.class);
		saveRecord(bpartner);
		location = newInstance(I_C_BPartner_Location.class);
		location.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		saveRecord(location);

		invoice = newInstance(I_C_Invoice.class);
		invoice.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		invoice.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
		saveRecord(invoice);
	}

	// ---- processWorkPackage: nothing is mailed, the work package still ends without error ----

	@Test
	void onlyInactiveRecipients_noneQualifies_notMailed_noException()
	{
		final I_AD_User oldContact = createContact(bpartner, "oldContact", "oldContact@contact.test", true);
		final I_C_Doc_Outbound_Log log = createInvoiceLog(oldContact, "oldContact@contact.test", null, null);
		deactivate(oldContact);

		final Result result = processor.processWorkPackage(createWorkPackageFor(log), null);

		assertThat(result).isEqualTo(Result.SUCCESS);
		assertThat(recordingSender.sentMails).isEmpty();
	}

	@Test
	void toAddressOnlyOfInactiveData_noReResolve_notMailed_noException()
	{
		location.setEMail("location@location.test");
		saveRecord(location);
		final I_AD_User contactWithoutEMail = createContact(bpartner, "contactWithoutEMail", null, false);
		final I_C_Doc_Outbound_Log log = createInvoiceLog(contactWithoutEMail, "location@location.test", null, null);
		location.setIsActive(false);
		saveRecord(location);

		final Result result = processor.processWorkPackage(createWorkPackageFor(log), null);

		assertThat(result).isEqualTo(Result.SUCCESS);
		assertThat(recordingSender.sentMails).isEmpty();
	}

	@Test
	void blankAddress_skipped_noException()
	{
		final I_C_Doc_Outbound_Log log = createInvoiceLog(null, null, null, null);

		final Result result = processor.processWorkPackage(createWorkPackageFor(log), null);

		assertThat(result).isEqualTo(Result.SUCCESS);
		assertThat(recordingSender.sentMails).isEmpty();
	}

	// ---- isSendable: the mailed outcome ----

	@Test
	void toContactDeactivated_activeContactFound_isSendable_addressOfActiveContact()
	{
		final I_AD_User oldContact = createContact(bpartner, "oldContact", "oldContact@contact.test", true);
		final I_AD_User newContact = createContact(bpartner, "newContact", "newContact@contact.test", true);
		invoice.setAD_User_ID(oldContact.getAD_User_ID());
		saveRecord(invoice);
		final I_C_Doc_Outbound_Log log = createInvoiceLog(oldContact, "oldContact@contact.test", null, null);
		deactivate(oldContact);

		final boolean sendable = processor.isSendable(log);

		refresh(log);
		assertThat(sendable).isTrue();
		assertThat(log.getCurrentEMailRecipient_ID()).isEqualTo(newContact.getAD_User_ID());
		assertThat(log.getCurrentEMailAddress()).isEqualTo("newContact@contact.test");
	}

	@Test
	void ccContactDeactivated_isSendable_ccReResolved()
	{
		final I_C_BPartner shipToPartner = newInstance(I_C_BPartner.class);
		saveRecord(shipToPartner);
		bpartner.setIsInvoiceEmailCcToMember(true);
		saveRecord(bpartner);

		final I_AD_User billContact = createContact(bpartner, "billContact", "billContact@contact.test", true);
		final I_AD_User ccOld = createContact(shipToPartner, "ccOld", "ccOld@contact.test", false);
		final I_AD_User shipToDefault = createContact(shipToPartner, "shipToDefault", "shipToDefault@contact.test", false);
		shipToDefault.setIsShipToContact_Default(true);
		saveRecord(shipToDefault);

		final I_C_Order order = newInstance(I_C_Order.class);
		order.setC_BPartner_ID(shipToPartner.getC_BPartner_ID());
		order.setAD_User_ID(ccOld.getAD_User_ID());
		saveRecord(order);
		invoice.setC_Order_ID(order.getC_Order_ID());
		saveRecord(invoice);

		final I_C_Doc_Outbound_Log log = createInvoiceLog(billContact, "billContact@contact.test", ccOld, "ccOld@contact.test");
		deactivate(ccOld);

		final boolean sendable = processor.isSendable(log);

		refresh(log);
		assertThat(sendable).isTrue();
		assertThat(log.getCurrentEMailAddress()).isEqualTo("billContact@contact.test");
		assertThat(log.getCurrentEMailCCRecipient_ID()).isEqualTo(shipToDefault.getAD_User_ID());
		assertThat(log.getCurrentEMailAddressCC()).isEqualTo("shipToDefault@contact.test");
	}

	@Test
	void partnerEMailEqualsInactiveContactEMail_isSendable()
	{
		final I_AD_User inactiveContact = createContact(bpartner, "inactiveContact", "shared@contact.test", false);
		deactivate(inactiveContact);
		bpartner.setEMail("shared@contact.test");
		saveRecord(bpartner);
		final I_AD_User activeContact = createContact(bpartner, "activeContact", null, false);
		final I_C_Order order = newInstance(I_C_Order.class);
		order.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		order.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
		order.setAD_User_ID(activeContact.getAD_User_ID());
		saveRecord(order);
		final I_C_Doc_Outbound_Log log = createLog(I_C_Order.Table_Name, order.getC_Order_ID(), activeContact, "shared@contact.test", null, null);

		final boolean sendable = processor.isSendable(log);

		refresh(log);
		assertThat(sendable).isTrue();
		assertThat(log.getCurrentEMailAddress()).isEqualTo("shared@contact.test");
	}

	// ---- helpers ----

	private I_AD_User createContact(final I_C_BPartner partner, final String name, @Nullable final String eMail, final boolean invoiceEmailEnabled)
	{
		final I_AD_User user = newInstance(I_AD_User.class);
		user.setName(name);
		user.setEMail(eMail);
		user.setC_BPartner_ID(partner.getC_BPartner_ID());
		user.setIsInvoiceEmailEnabled(invoiceEmailEnabled ? "Y" : "N");
		saveRecord(user);
		return user;
	}

	private static void deactivate(final I_AD_User user)
	{
		user.setIsActive(false);
		saveRecord(user);
	}

	private I_C_Doc_Outbound_Log createInvoiceLog(
			@Nullable final I_AD_User to,
			@Nullable final String toEMail,
			@Nullable final I_AD_User cc,
			@Nullable final String ccEMail)
	{
		return createLog(I_C_Invoice.Table_Name, invoice.getC_Invoice_ID(), to, toEMail, cc, ccEMail);
	}

	private I_C_Doc_Outbound_Log createLog(
			final String tableName,
			final int recordId,
			@Nullable final I_AD_User to,
			@Nullable final String toEMail,
			@Nullable final I_AD_User cc,
			@Nullable final String ccEMail)
	{
		final I_C_Doc_Outbound_Log log = newInstance(I_C_Doc_Outbound_Log.class);
		log.setAD_Table_ID(Services.get(IADTableDAO.class).retrieveTableId(tableName));
		log.setRecord_ID(recordId);
		log.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		log.setCurrentEMailRecipient_ID(to != null ? to.getAD_User_ID() : -1);
		log.setCurrentEMailCCRecipient_ID(cc != null ? cc.getAD_User_ID() : -1);
		saveRecord(log);

		// set explicitly after the first save, so that the interceptor's own computation does not influence the starting state
		log.setCurrentEMailAddress(toEMail);
		log.setCurrentEMailAddressCC(ccEMail);
		saveRecord(log);
		return log;
	}

	private I_C_Queue_WorkPackage createWorkPackageFor(@NonNull final I_C_Doc_Outbound_Log log)
	{
		final I_AD_Archive archive = newInstance(I_AD_Archive.class);
		saveRecord(archive);

		final I_C_Doc_Outbound_Log_Line logLine = newInstance(I_C_Doc_Outbound_Log_Line.class);
		logLine.setC_Doc_Outbound_Log_ID(log.getC_Doc_Outbound_Log_ID());
		logLine.setAD_Archive_ID(archive.getAD_Archive_ID());
		saveRecord(logLine);

		final I_C_Queue_WorkPackage workPackage = newInstance(I_C_Queue_WorkPackage.class);
		saveRecord(workPackage);

		final I_C_Queue_Element element = newInstance(I_C_Queue_Element.class);
		element.setC_Queue_WorkPackage_ID(workPackage.getC_Queue_WorkPackage_ID());
		element.setAD_Table_ID(Services.get(IADTableDAO.class).retrieveTableId(I_C_Doc_Outbound_Log_Line.Table_Name));
		element.setRecord_ID(logLine.getC_Doc_Outbound_Log_Line_ID());
		saveRecord(element);

		return workPackage;
	}

	private static class RecordingMailSender implements MailSender
	{
		private final List<EMail> sentMails = new ArrayList<>();

		@Override
		public MailboxType getMailboxType() {return MailboxType.SMTP;}

		@Override
		public EMailSentStatus send(@NonNull final EMail mail)
		{
			sentMails.add(mail);
			return EMailSentStatus.ok(null);
		}
	}
}
