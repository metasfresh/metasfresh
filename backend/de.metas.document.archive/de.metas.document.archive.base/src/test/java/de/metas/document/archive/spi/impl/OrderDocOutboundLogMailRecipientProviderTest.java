package de.metas.document.archive.spi.impl;

import de.metas.bpartner.service.IBPartnerBL;
import de.metas.bpartner.service.impl.BPartnerBL;
import de.metas.document.archive.mailrecipient.DocOutBoundRecipientService;
import de.metas.document.archive.mailrecipient.DocOutBoundRecipients;
import de.metas.document.archive.mailrecipient.DocOutboundLogMailRecipientRequest;
import de.metas.document.archive.mailrecipient.impl.OrderDocOutboundLogMailRecipientProvider;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
import de.metas.order.impl.OrderEmailPropagationSysConfigRepository;
import de.metas.organization.OrgId;
import de.metas.user.UserRepository;
import de.metas.util.Services;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_AD_SysConfig;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Fixture mirrors the customer reference case: one partner, one location without e-mail,
 * contacts A, C, D inactive and B active at the location (A sorts first), E inactive without location.
 */
public class OrderDocOutboundLogMailRecipientProviderTest
{
	private OrderDocOutboundLogMailRecipientProvider provider;

	private I_C_BPartner bpartner;
	private I_C_BPartner_Location location;
	private I_AD_User contactA;
	private I_AD_User contactB;

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();

		final BPartnerBL bpartnerBL = new BPartnerBL(new UserRepository());
		Services.registerService(IBPartnerBL.class, bpartnerBL);

		final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
		provider = new OrderDocOutboundLogMailRecipientProvider(
				new DocOutBoundRecipientService(bpartnerBL),
				bpartnerBL,
				new OrderEmailPropagationSysConfigRepository(sysConfigBL));

		bpartner = newInstance(I_C_BPartner.class);
		saveRecord(bpartner);
		location = newInstance(I_C_BPartner_Location.class);
		location.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		saveRecord(location);

		contactA = createContact("contactA_inactive", false, true);
		contactB = createContact("contactB_active", true, true);
		createContact("contactC_inactive", false, true);
		createContact("contactD_inactive", false, true);
		createContact("contactE_inactive_noLocation", false, false);
	}

	private I_AD_User createContact(final String identifier, final boolean active, final boolean atLocation)
	{
		final I_AD_User user = newInstance(I_AD_User.class);
		user.setName(identifier);
		user.setEMail(identifier + "@contact.test");
		user.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		if (atLocation)
		{
			user.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
		}
		user.setIsActive(active);
		saveRecord(user);
		return user;
	}

	private I_C_Order createOrder(final I_AD_User storedContact, final I_AD_User storedBillContact, final String documentEMail)
	{
		final I_C_Order order = newInstance(I_C_Order.class);
		order.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		order.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
		if (storedContact != null)
		{
			order.setAD_User_ID(storedContact.getAD_User_ID());
		}
		if (storedBillContact != null)
		{
			order.setBill_User_ID(storedBillContact.getAD_User_ID());
		}
		order.setEMail(documentEMail);
		saveRecord(order);
		return order;
	}

	private void setPropagation(final boolean on)
	{
		final I_AD_SysConfig sysConfig = newInstance(I_AD_SysConfig.class);
		sysConfig.setName(OrderEmailPropagationSysConfigRepository.SYS_CONFIG_C_Order_Email_Propagation);
		sysConfig.setValue(on ? I_C_Doc_Outbound_Log.Table_Name : "N");
		saveRecord(sysConfig);
	}

	private Optional<DocOutBoundRecipients> provide(final I_C_Order order)
	{
		return provider.provideMailRecipient(
				DocOutboundLogMailRecipientRequest.builder()
						.recordRef(TableRecordReference.of(I_C_Order.Table_Name, order.getC_Order_ID()))
						.clientId(ClientId.ofRepoId(order.getAD_Client_ID()))
						.orgId(OrgId.ofRepoId(order.getAD_Org_ID()))
						.build());
	}

	private void deactivate(final I_AD_User user)
	{
		user.setIsActive(false);
		saveRecord(user);
	}

	private void assertRecipient(final Optional<DocOutBoundRecipients> result, final I_AD_User expectedUser, final String expectedEMail)
	{
		assertThat(result).isPresent();
		assertThat(result.get().getTo().getId().getRepoId()).isEqualTo(expectedUser.getAD_User_ID());
		assertThat(result.get().getTo().getEmailAddress()).isEqualTo(expectedEMail);
	}

	// TC3e
	@Test
	void orderContactInactive_skipped()
	{
		final Optional<DocOutBoundRecipients> result = provide(createOrder(contactA, null, null));

		assertRecipient(result, contactB, "contactB_active@contact.test");
	}

	// TC3e
	@Test
	void billContactInactive_skipped()
	{
		final Optional<DocOutBoundRecipients> result = provide(createOrder(null, contactA, null));

		assertRecipient(result, contactB, "contactB_active@contact.test");
	}

	// TC4f1
	@Test
	void activeContactWithoutEMail_noLocationEMail_partnerEMailEqualsInactiveContactEMail_usesPartnerEMail()
	{
		setPropagation(true);
		contactB.setEMail(null);
		saveRecord(contactB);
		bpartner.setEMail("contactA_inactive@contact.test");
		saveRecord(bpartner);

		final Optional<DocOutBoundRecipients> result = provide(createOrder(contactB, null, null));

		assertRecipient(result, contactB, "contactA_inactive@contact.test");
	}

	// TC4f2
	@Test
	void documentEMailEqualsPartnerEMail_propagationOn_used()
	{
		setPropagation(true);
		bpartner.setEMail("partner@contact.test");
		saveRecord(bpartner);

		final Optional<DocOutBoundRecipients> result = provide(createOrder(null, null, "partner@contact.test"));

		assertRecipient(result, contactB, "partner@contact.test");
	}

	// TC4c
	@Test
	void documentEMailOfInactiveContact_propagationOn_notUsed()
	{
		setPropagation(true);

		final Optional<DocOutBoundRecipients> result = provide(createOrder(null, null, "contactA_inactive@contact.test"));

		assertRecipient(result, contactB, "contactB_active@contact.test");
	}

	@Test
	void allContactsInactive_noRecipient()
	{
		deactivate(contactB);

		assertThat(provide(createOrder(null, null, null))).isEmpty();
	}
}
