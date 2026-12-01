package de.metas.document.archive.mailrecipient;

import com.google.common.collect.ImmutableList;
import de.metas.bpartner.service.IBPartnerBL;
import de.metas.bpartner.service.impl.BPartnerBL;
import de.metas.document.archive.api.impl.DocOutboundService;
import de.metas.document.archive.interceptor.C_Doc_Outbound_Log;
import de.metas.document.archive.mailrecipient.impl.InvoiceDocOutboundLogMailRecipientProvider;
import de.metas.document.archive.mailrecipient.impl.OrderDocOutboundLogMailRecipientProvider;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
import de.metas.order.impl.OrderEmailPropagationSysConfigRepository;
import de.metas.user.UserRepository;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.modelvalidator.IModelInterceptorRegistry;
import org.adempiere.ad.table.api.IADTableDAO;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Invoice;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.util.Optional;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

class DocOutboundLogRecipientRecheckServiceTest
{
	private I_C_BPartner bpartner;
	private I_C_BPartner_Location location;
	private I_C_Invoice invoice;

	/** what the test-local default provider (used for the {@code I_Test} row) hands out */
	private DocOutBoundRecipients defaultProviderResult;

	private DocOutboundLogRecipientRecheckService service;

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();

		final BPartnerBL bpartnerBL = new BPartnerBL(new UserRepository());
		Services.registerService(IBPartnerBL.class, bpartnerBL);

		final DocOutBoundRecipientService recipientService = new DocOutBoundRecipientService(bpartnerBL);
		final OrderEmailPropagationSysConfigRepository propagationRepo = new OrderEmailPropagationSysConfigRepository(Services.get(org.adempiere.service.ISysConfigBL.class));

		final DocOutboundLogMailRecipientProvider defaultProvider = new DocOutboundLogMailRecipientProvider()
		{
			@Override
			public boolean isDefault() {return true;}

			@Override
			public String getTableName() {return null;}

			@Override
			public Optional<DocOutBoundRecipients> provideMailRecipient(final DocOutboundLogMailRecipientRequest request)
			{
				return Optional.ofNullable(defaultProviderResult);
			}
		};

		final DocOutboundLogMailRecipientRegistry registry = new DocOutboundLogMailRecipientRegistry(Optional.of(ImmutableList.of(
				new InvoiceDocOutboundLogMailRecipientProvider(recipientService, propagationRepo, bpartnerBL),
				new OrderDocOutboundLogMailRecipientProvider(recipientService, bpartnerBL, propagationRepo),
				defaultProvider)));

		Services.get(IModelInterceptorRegistry.class).addModelInterceptor(
				new C_Doc_Outbound_Log(recipientService, propagationRepo, DocOutboundService.newInstanceForUnitTesting()));

		service = new DocOutboundLogRecipientRecheckService(registry, recipientService, bpartnerBL);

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

	private I_AD_User createContact(final String name, @Nullable final String eMail, final boolean invoiceEmailEnabled)
	{
		return createContact(bpartner, name, eMail, invoiceEmailEnabled);
	}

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

	private void deactivate(final I_AD_User user)
	{
		user.setIsActive(false);
		saveRecord(user);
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

	private I_C_Doc_Outbound_Log createInvoiceLog(@Nullable final I_AD_User to, @Nullable final String toEMail)
	{
		return createLog(I_C_Invoice.Table_Name, invoice.getC_Invoice_ID(), to, toEMail, null, null);
	}

	private I_C_Order createOrder(@Nullable final I_AD_User contact)
	{
		final I_C_Order order = newInstance(I_C_Order.class);
		order.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		order.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
		if (contact != null)
		{
			order.setAD_User_ID(contact.getAD_User_ID());
		}
		saveRecord(order);
		return order;
	}

	// TC8a (invoice)
	@Test
	void toContactDeactivated_reResolvedToActiveContact()
	{
		final I_AD_User oldContact = createContact("oldContact", "oldContact@contact.test", true);
		final I_AD_User newContact = createContact("newContact", "newContact@contact.test", true);
		invoice.setAD_User_ID(oldContact.getAD_User_ID());
		saveRecord(invoice);
		final I_C_Doc_Outbound_Log log = createInvoiceLog(oldContact, "oldContact@contact.test");
		deactivate(oldContact);

		final boolean sendable = service.prepareForSending(log);

		refresh(log);
		assertThat(sendable).isTrue();
		assertThat(log.getCurrentEMailRecipient_ID()).isEqualTo(newContact.getAD_User_ID());
		assertThat(log.getCurrentEMailAddress()).isEqualTo("newContact@contact.test");
	}

	// TC8a (dunning-shaped: the table has no document/location e-mail, so the interceptor's recompute would erase the provider's address)
	@Test
	void toContactDeactivated_tableWithoutLocationEmailRecompute_keepsProviderAddress()
	{
		final I_AD_User oldContact = createContact("oldContact", "oldContact@contact.test", false);
		final I_AD_User newContact = createContact("newContact", null, false);
		final I_Test testRecord = newInstance(I_Test.class);
		saveRecord(testRecord);
		final I_C_Doc_Outbound_Log log = createLog(I_Test.Table_Name, testRecord.getTest_ID(), oldContact, "oldContact@contact.test", null, null);
		deactivate(oldContact);
		defaultProviderResult = DocOutBoundRecipients.builder()
				.to(DocOutBoundRecipient.builder()
						.id(DocOutBoundRecipientId.ofRepoId(newContact.getAD_User_ID()))
						.emailAddress("provider.address@contact.test")
						.build())
				.build();

		final boolean sendable = service.prepareForSending(log);

		refresh(log);
		assertThat(sendable).isTrue();
		assertThat(log.getCurrentEMailRecipient_ID()).isEqualTo(newContact.getAD_User_ID());
		assertThat(log.getCurrentEMailAddress()).isEqualTo("provider.address@contact.test");
	}

	// TC8b
	@Test
	void ccContactDeactivated_reResolvedCc()
	{
		final I_C_BPartner shipToPartner = newInstance(I_C_BPartner.class);
		saveRecord(shipToPartner);
		bpartner.setIsInvoiceEmailCcToMember(true);
		saveRecord(bpartner);

		final I_AD_User billContact = createContact("billContact", "billContact@contact.test", true);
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

		final I_C_Doc_Outbound_Log log = createLog(I_C_Invoice.Table_Name, invoice.getC_Invoice_ID(),
				billContact, "billContact@contact.test", ccOld, "ccOld@contact.test");
		deactivate(ccOld);

		final boolean sendable = service.prepareForSending(log);

		refresh(log);
		assertThat(sendable).isTrue();
		assertThat(log.getCurrentEMailRecipient_ID()).isEqualTo(billContact.getAD_User_ID());
		assertThat(log.getCurrentEMailAddress()).isEqualTo("billContact@contact.test");
		assertThat(log.getCurrentEMailCCRecipient_ID()).isEqualTo(shipToDefault.getAD_User_ID());
		assertThat(log.getCurrentEMailAddressCC()).isEqualTo("shipToDefault@contact.test");
	}

	// TC8c
	@Test
	void addressOnlyRow_locationDeactivated_returnsFalse_noException()
	{
		location.setEMail("location@location.test");
		saveRecord(location);
		final I_C_Doc_Outbound_Log log = createInvoiceLog(null, "location@location.test");
		location.setIsActive(false);
		saveRecord(location);

		final boolean sendable = service.prepareForSending(log);

		refresh(log);
		assertThat(sendable).isFalse();
		assertThat(log.getCurrentEMailAddress()).isNull();
	}

	// TC8d
	@Test
	void activeToWithoutOwnEMail_locationDeactivated_reResolved()
	{
		location.setEMail("location@location.test");
		saveRecord(location);
		bpartner.setEMail("partner@contact.test");
		saveRecord(bpartner);
		final I_AD_User contact = createContact("contactWithoutEMail", null, false);
		final I_C_Order order = createOrder(contact);
		final I_C_Doc_Outbound_Log log = createLog(I_C_Order.Table_Name, order.getC_Order_ID(), contact, "location@location.test", null, null);
		location.setIsActive(false);
		saveRecord(location);

		final boolean sendable = service.prepareForSending(log);

		refresh(log);
		assertThat(sendable).isTrue();
		assertThat(log.getCurrentEMailRecipient_ID()).isEqualTo(contact.getAD_User_ID());
		assertThat(log.getCurrentEMailAddress()).isEqualTo("partner@contact.test");
	}

	// TC4f3
	@Test
	void partnerEMailEqualsInactiveContactEMail_orderRow_staysSendable()
	{
		final I_AD_User inactiveContact = createContact("inactiveContact", "shared@contact.test", false);
		deactivate(inactiveContact);
		bpartner.setEMail("shared@contact.test");
		saveRecord(bpartner);
		final I_AD_User activeContact = createContact("activeContact", null, false);
		final I_C_Order order = createOrder(activeContact);
		final I_C_Doc_Outbound_Log log = createLog(I_C_Order.Table_Name, order.getC_Order_ID(), activeContact, "shared@contact.test", null, null);

		final boolean sendable = service.prepareForSending(log);

		refresh(log);
		assertThat(sendable).isTrue();
		assertThat(log.getCurrentEMailRecipient_ID()).isEqualTo(activeContact.getAD_User_ID());
		assertThat(log.getCurrentEMailAddress()).isEqualTo("shared@contact.test");
	}

	@Test
	void noToRecipientQualifies_returnsFalse_noException()
	{
		final I_AD_User oldContact = createContact("oldContact", "oldContact@contact.test", true);
		final I_C_Doc_Outbound_Log log = createInvoiceLog(oldContact, "oldContact@contact.test");
		deactivate(oldContact);

		final boolean sendable = service.prepareForSending(log);

		refresh(log);
		assertThat(sendable).isFalse();
		assertThat(log.getCurrentEMailAddress()).isNull();
	}

	@Test
	void allActive_unchanged_returnsTrue()
	{
		final I_AD_User contact = createContact("contact", "contact@contact.test", true);
		final I_C_Doc_Outbound_Log log = createInvoiceLog(contact, "contact@contact.test");

		final boolean sendable = service.prepareForSending(log);

		refresh(log);
		assertThat(sendable).isTrue();
		assertThat(log.getCurrentEMailRecipient_ID()).isEqualTo(contact.getAD_User_ID());
		assertThat(log.getCurrentEMailAddress()).isEqualTo("contact@contact.test");
	}
}
