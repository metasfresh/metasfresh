package de.metas.dunning.document.archive;

import de.metas.bpartner.service.IBPartnerBL;
import de.metas.bpartner.service.impl.BPartnerBL;
import de.metas.document.archive.mailrecipient.DocOutBoundRecipientService;
import de.metas.document.archive.mailrecipient.DocOutBoundRecipients;
import de.metas.document.archive.mailrecipient.DocOutboundLogMailRecipientRequest;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
import de.metas.dunning.DunningTestBase;
import de.metas.dunning.api.IDunnableDoc;
import de.metas.dunning.api.impl.DefaultDunningCandidateProducer;
import de.metas.dunning.api.impl.DefaultDunningProducer;
import de.metas.dunning.api.impl.PlainDunningContext;
import de.metas.dunning.interfaces.I_C_Dunning;
import de.metas.dunning.interfaces.I_C_DunningLevel;
import de.metas.dunning.invoice.DunningService;
import de.metas.dunning.invoice.api.impl.DunnableDocBuilder;
import de.metas.dunning.model.I_C_DunningDoc;
import de.metas.dunning.model.I_C_DunningDoc_Line;
import de.metas.dunning.model.I_C_DunningDoc_Line_Source;
import de.metas.dunning.model.I_C_Dunning_Candidate;
import de.metas.order.impl.OrderEmailPropagationSysConfigRepository;
import de.metas.organization.OrgId;
import de.metas.user.UserRepository;
import de.metas.util.Services;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_AD_SysConfig;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Invoice;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.Date;
import java.util.Optional;

import static org.adempiere.model.InterfaceWrapperHelper.getModelTableId;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.save;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/*
 * #%L
 * de.metas.dunning
 * %%
 * Copyright (C) 2018 metas GmbH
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

@SuppressWarnings("DataFlowIssue")
public class DunningDocOutboundLogMailRecipientProviderTest extends DunningTestBase
{
	private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
	private final OrderEmailPropagationSysConfigRepository orderEmailPropagationSysConfigRepository = new OrderEmailPropagationSysConfigRepository(sysConfigBL);
	private final UserRepository userRepository = new UserRepository();
	private final BPartnerBL bpartnerBL = new BPartnerBL(userRepository);
	private final DunningDocOutboundLogMailRecipientProvider dunningDocOutboundLogMailRecipientProvider = new DunningDocOutboundLogMailRecipientProvider(
			new DocOutBoundRecipientService(bpartnerBL),
			orderEmailPropagationSysConfigRepository,
			bpartnerBL,
			new DunningService());
	private final DefaultDunningCandidateProducer defaultDunningCandidateProducer = new DefaultDunningCandidateProducer();
	private DefaultDunningProducer producer;

	private I_C_BPartner bPartnerRecord;
	private I_C_BPartner_Location bPartnerLocationRecord;

	private I_C_DunningLevel dunningLevel1_10;

	@SuppressWarnings({ "SameParameterValue", "deprecation" })
	private static Date date(final int year, final int month, final int day) {return TimeUtil.getDay(year, month, day);}

	@Override
	protected void createMasterData()
	{
		AdempiereTestHelper.get().init();

		bPartnerRecord = newInstance(I_C_BPartner.class);
		saveRecord(bPartnerRecord);

		bPartnerLocationRecord = newInstance(I_C_BPartner_Location.class);
		bPartnerLocationRecord.setC_BPartner_ID(bPartnerRecord.getC_BPartner_ID());
		save(bPartnerLocationRecord);

		//
		// Setup Levels
		final I_C_Dunning dunning = createDunning("Dunning");
		dunning.setCreateLevelsSequentially(true);
		InterfaceWrapperHelper.save(dunning);

		// dunning, DaysBetweenDunning, DaysAfterDue, InterestPercent
		dunningLevel1_10 = createDunningLevel(dunning, 0, 10, 0);
		dunningLevel1_10.setName("Level1");
		dunningLevel1_10.setIsWriteOff(false);
		InterfaceWrapperHelper.save(dunningLevel1_10);

		producer = new DefaultDunningProducer();

		Services.registerService(IBPartnerBL.class, bpartnerBL);
	}

	@Test
	public void provideMailRecipient_dunned_invoices_with_common_email_user()
	{
		final org.compiere.model.I_AD_User userRecord = createUserRecord("userRecord.EMail");

		final I_C_Invoice invoiceRecord1 = createInvoiceRecord(userRecord, null);
		final I_C_Invoice invoiceRecord2 = createInvoiceRecord(userRecord, null);

		final I_C_Dunning_Candidate candidateRecord1 = createCandidateRecord(invoiceRecord1);
		final I_C_Dunning_Candidate candidateRecord2 = createCandidateRecord(invoiceRecord2);

		final I_C_DunningDoc dunningDocRecord = createDunningDocRecord();

		final I_C_DunningDoc_Line docLineRecord1 = createDocLineRecord(dunningDocRecord);
		final I_C_DunningDoc_Line docLineRecord2 = createDocLineRecord(dunningDocRecord);

		createDocLineSourceRecord(candidateRecord1, docLineRecord1);
		createDocLineSourceRecord(candidateRecord2, docLineRecord2);

		// invoke the method under test
		final Optional<DocOutBoundRecipients> result = dunningDocOutboundLogMailRecipientProvider.provideMailRecipient(
				DocOutboundLogMailRecipientRequest.builder()
						.recordRef(TableRecordReference.of(I_C_DunningDoc.Table_Name, dunningDocRecord.getC_DunningDoc_ID()))
						.clientId(ClientId.ofRepoId(dunningDocRecord.getAD_Client_ID()))
						.orgId(OrgId.ofRepoId(dunningDocRecord.getAD_Org_ID()))
						.build());

		assertThat(result).isPresent();
		assertThat(result.get().getTo().getId().getRepoId()).isEqualTo(userRecord.getAD_User_ID());
		assertThat(result.get().getTo().getEmailAddress()).isEqualTo("userRecord.EMail");
	}

	@Test
	public void provideMailRecipient_dunned_invoices_with_common_email_SysConfigNoTable()
	{
		final org.compiere.model.I_AD_User userRecord = createUserRecord("userRecord.EMail");

		final I_C_Invoice invoiceRecord1 = createInvoiceRecord(userRecord, "test@test.test");
		final I_C_Invoice invoiceRecord2 = createInvoiceRecord(userRecord, "test@test.test");

		final I_C_Dunning_Candidate candidateRecord1 = createCandidateRecord(invoiceRecord1);
		final I_C_Dunning_Candidate candidateRecord2 = createCandidateRecord(invoiceRecord2);

		final I_C_DunningDoc dunningDocRecord = createDunningDocRecord();

		final I_C_DunningDoc_Line docLineRecord1 = createDocLineRecord(dunningDocRecord);
		final I_C_DunningDoc_Line docLineRecord2 = createDocLineRecord(dunningDocRecord);

		createDocLineSourceRecord(candidateRecord1, docLineRecord1);
		createDocLineSourceRecord(candidateRecord2, docLineRecord2);

		createSysConfigOrderEmailPropagation("N");

		// invoke the method under test
		final Optional<DocOutBoundRecipients> result = dunningDocOutboundLogMailRecipientProvider.provideMailRecipient(
				DocOutboundLogMailRecipientRequest.builder()
						.recordRef(TableRecordReference.of(I_C_DunningDoc.Table_Name, dunningDocRecord.getC_DunningDoc_ID()))
						.clientId(ClientId.ofRepoId(dunningDocRecord.getAD_Client_ID()))
						.orgId(OrgId.ofRepoId(dunningDocRecord.getAD_Org_ID()))
						.build());

		assertThat(result).isPresent();
		assertThat(result.get().getTo().getId().getRepoId()).isEqualTo(userRecord.getAD_User_ID());
		assertThat(result.get().getTo().getEmailAddress()).isEqualTo("userRecord.EMail");
	}

	@Test
	public void provideMailRecipient_dunned_invoices_with_common_email_SysConfigTable_C_DocOutboundLog()
	{
		final org.compiere.model.I_AD_User userRecord = createUserRecord("userRecord.EMail");

		final I_C_Invoice invoiceRecord1 = createInvoiceRecord(userRecord, "test@test.test");
		final I_C_Invoice invoiceRecord2 = createInvoiceRecord(userRecord, "test@test.test");

		final I_C_Dunning_Candidate candidateRecord1 = createCandidateRecord(invoiceRecord1);
		final I_C_Dunning_Candidate candidateRecord2 = createCandidateRecord(invoiceRecord2);

		final I_C_DunningDoc dunningDocRecord = createDunningDocRecord();

		final I_C_DunningDoc_Line docLineRecord1 = createDocLineRecord(dunningDocRecord);
		final I_C_DunningDoc_Line docLineRecord2 = createDocLineRecord(dunningDocRecord);

		createDocLineSourceRecord(candidateRecord1, docLineRecord1);
		createDocLineSourceRecord(candidateRecord2, docLineRecord2);

		createSysConfigOrderEmailPropagation(I_C_Doc_Outbound_Log.Table_Name);

		// invoke the method under test
		final Optional<DocOutBoundRecipients> result = dunningDocOutboundLogMailRecipientProvider.provideMailRecipient(
				DocOutboundLogMailRecipientRequest.builder()
						.recordRef(TableRecordReference.of(I_C_DunningDoc.Table_Name, dunningDocRecord.getC_DunningDoc_ID()))
						.clientId(ClientId.ofRepoId(dunningDocRecord.getAD_Client_ID()))
						.orgId(OrgId.ofRepoId(dunningDocRecord.getAD_Org_ID()))
						.build());

		assertThat(result).isPresent();
		assertThat(result.get().getTo().getId().getRepoId()).isEqualTo(userRecord.getAD_User_ID());
		assertThat(result.get().getTo().getEmailAddress()).isEqualTo("test@test.test");
	}

	@Test
	public void provideMailRecipient_dunned_invoices_without_common_emailuser()
	{
		final org.compiere.model.I_AD_User invoiceUserRecord = createUserRecord("userRecord.EMail");

		final org.compiere.model.I_AD_User bPartnerUserRecord = newInstance(I_AD_User.class);
		bPartnerUserRecord.setName("bPartnerUserRecord");
		bPartnerUserRecord.setEMail("bPartnerUserRecord.EMail");
		bPartnerUserRecord.setC_BPartner_ID(bPartnerRecord.getC_BPartner_ID());
		saveRecord(bPartnerUserRecord);

		final I_C_Invoice invoiceRecord1 = createInvoiceRecord(invoiceUserRecord, null);
		final I_C_Invoice invoiceRecord2 = createInvoiceRecord(null, null);

		final I_C_Dunning_Candidate candidateRecord1 = createCandidateRecord(invoiceRecord1);
		final I_C_Dunning_Candidate candidateRecord2 = createCandidateRecord(invoiceRecord2);

		final I_C_DunningDoc dunningDocRecord = createDunningDocRecord();

		final I_C_DunningDoc_Line docLineRecord1 = createDocLineRecord(dunningDocRecord);
		final I_C_DunningDoc_Line docLineRecord2 = createDocLineRecord(dunningDocRecord);

		createDocLineSourceRecord(candidateRecord1, docLineRecord1);
		createDocLineSourceRecord(candidateRecord2, docLineRecord2);

		// invoke the method under test
		final Optional<DocOutBoundRecipients> result = dunningDocOutboundLogMailRecipientProvider.provideMailRecipient(
				DocOutboundLogMailRecipientRequest.builder()
						.recordRef(TableRecordReference.of(I_C_DunningDoc.Table_Name, dunningDocRecord.getC_DunningDoc_ID()))
						.clientId(ClientId.ofRepoId(dunningDocRecord.getAD_Client_ID()))
						.orgId(OrgId.ofRepoId(dunningDocRecord.getAD_Org_ID()))
						.build());

		assertThat(result).isPresent();
		assertThat(result.get().getTo().getId().getRepoId()).isEqualTo(bPartnerUserRecord.getAD_User_ID());
		assertThat(result.get().getTo().getEmailAddress()).isEqualTo("bPartnerUserRecord.EMail");
	}

	@Test
	public void provideMailRecipient_dunned_invoices_with_dunning_email_user()
	{
		final org.compiere.model.I_AD_User dunningUserRecord = createUserRecord("dunningUserRecord.EMail", true);

		final org.compiere.model.I_AD_User userRecord = createUserRecord("userRecord.EMail");

		final I_C_Invoice invoiceRecord1 = createInvoiceRecord(userRecord, "invoiceRecord.EMail");

		final Date dunningDate = date(2013, 2, 1);
		final PlainDunningContext context = createPlainDunningContext(dunningDate, dunningLevel1_10);

		final IDunnableDoc sourceDoc = new DunnableDocBuilder()
				.setTableName(de.metas.adempiere.model.I_C_Invoice.Table_Name)
				.setRecord_ID(invoiceRecord1.getC_Invoice_ID())
				.setAD_Client_ID(1)
				.setAD_Org_ID(1)
				.setC_BPartner_ID(invoiceRecord1.getC_BPartner_ID())
				.setC_BPartner_Location_ID(invoiceRecord1.getC_BPartner_Location_ID())
				.setContact_ID(invoiceRecord1.getAD_User_ID())
				.setC_Currency_ID(currencyEUR.getRepoId())
				.setInDispute(false) // isInDispute
				//
				.setTotalAmt(BigDecimal.valueOf(100)) // totalAmt,
				.setOpenAmt(BigDecimal.valueOf(100)) // openAmt,
				//
				.setDueDate(date(2013, 1, 1)) // dueDate,
				.setGraceDate(null)
				.setDaysDue(15) // daysDue,
				.create();

		final I_C_Dunning_Candidate candidateRecord1 = defaultDunningCandidateProducer.createDunningCandidate(context, sourceDoc);
		Assertions.assertNotNull(candidateRecord1, "Candidate shall be generated");

		producer.setDunningContext(context);
		producer.addCandidate(candidateRecord1);
		producer.finish();

		final I_C_DunningDoc dunningDoc = retrieveDunningDocForCandidate(candidateRecord1);
		Assertions.assertNotNull(dunningDoc, "No dunning doc found for " + candidateRecord1);

		assertThat(dunningDoc.getC_Dunning_Contact_ID()).isEqualTo(dunningUserRecord.getAD_User_ID());

		final DocOutBoundRecipients result = dunningDocOutboundLogMailRecipientProvider.provideMailRecipient(
						DocOutboundLogMailRecipientRequest.builder()
								.recordRef(TableRecordReference.of(I_C_DunningDoc.Table_Name, dunningDoc.getC_DunningDoc_ID()))
								.clientId(ClientId.ofRepoId(dunningDoc.getAD_Client_ID()))
								.orgId(OrgId.ofRepoId(dunningDoc.getAD_Org_ID()))
								.build()
				)
				.orElse(null);

		assertThat(result).isNotNull();
		assertThat(result.getTo().getId().getRepoId()).isEqualTo(dunningUserRecord.getAD_User_ID());
		assertThat(result.getTo().getEmailAddress()).isEqualTo("dunningUserRecord.EMail");
	}

	private I_C_DunningDoc retrieveDunningDocForCandidate(final I_C_Dunning_Candidate candidate)
	{
		final I_C_DunningDoc_Line_Source lineSrc = db.getFirstOnly(I_C_DunningDoc_Line_Source.class, pojo -> pojo.getC_Dunning_Candidate_ID() == candidate.getC_Dunning_Candidate_ID());
		if (lineSrc == null)
		{
			return null;
		}
		return lineSrc.getC_DunningDoc_Line().getC_DunningDoc();
	}

	@Test
	public void provideMailRecipient_dunned_invoices_without_common_email()
	{
		final org.compiere.model.I_AD_User invoiceUserRecord = createUserRecord("userRecord.EMail");

		final org.compiere.model.I_AD_User bPartnerUserRecord = newInstance(I_AD_User.class);
		bPartnerUserRecord.setName("bPartnerUserRecord");
		bPartnerUserRecord.setEMail("bPartnerUserRecord.EMail");
		bPartnerUserRecord.setC_BPartner_ID(bPartnerRecord.getC_BPartner_ID());
		saveRecord(bPartnerUserRecord);

		final I_C_Invoice invoiceRecord1 = createInvoiceRecord(invoiceUserRecord, "test@test1.test");
		final I_C_Invoice invoiceRecord2 = createInvoiceRecord(bPartnerUserRecord, "test@test2.test");

		final I_C_Dunning_Candidate candidateRecord1 = createCandidateRecord(invoiceRecord1);
		final I_C_Dunning_Candidate candidateRecord2 = createCandidateRecord(invoiceRecord2);

		final I_C_DunningDoc dunningDocRecord = createDunningDocRecord();

		final I_C_DunningDoc_Line docLineRecord1 = createDocLineRecord(dunningDocRecord);
		final I_C_DunningDoc_Line docLineRecord2 = createDocLineRecord(dunningDocRecord);

		createDocLineSourceRecord(candidateRecord1, docLineRecord1);
		createDocLineSourceRecord(candidateRecord2, docLineRecord2);

		// invoke the method under test
		final Optional<DocOutBoundRecipients> result = dunningDocOutboundLogMailRecipientProvider.provideMailRecipient(
				DocOutboundLogMailRecipientRequest.builder()
						.recordRef(TableRecordReference.of(I_C_DunningDoc.Table_Name, dunningDocRecord.getC_DunningDoc_ID()))
						.clientId(ClientId.ofRepoId(dunningDocRecord.getAD_Client_ID()))
						.orgId(OrgId.ofRepoId(dunningDocRecord.getAD_Org_ID()))
						.build());

		assertThat(result).isPresent();
		assertThat(result.get().getTo().getId().getRepoId()).isEqualTo(bPartnerUserRecord.getAD_User_ID());
		assertThat(result.get().getTo().getEmailAddress()).isEqualTo("bPartnerUserRecord.EMail");
	}

	private I_AD_User createContact(final String identifier, final boolean isActive, final boolean atLocation)
	{
		final I_AD_User user = newInstance(I_AD_User.class);
		user.setName(identifier);
		user.setEMail(identifier + "@contact.test");
		user.setC_BPartner_ID(bPartnerRecord.getC_BPartner_ID());
		if (atLocation)
		{
			user.setC_BPartner_Location_ID(bPartnerLocationRecord.getC_BPartner_Location_ID());
		}
		user.setIsActive(isActive);
		saveRecord(user);
		return user;
	}

	/** Creates a dunning doc that dunns one invoice (with the given contact and e-mail), optionally naming a dunning contact. */
	private I_C_DunningDoc createDunningDocForInvoice(
			@Nullable final I_AD_User invoiceContact,
			@Nullable final String invoiceEmail,
			@Nullable final I_AD_User dunningContact)
	{
		final I_C_Invoice invoice = createInvoiceRecord(invoiceContact, invoiceEmail);
		final I_C_Dunning_Candidate candidate = createCandidateRecord(invoice);
		final I_C_DunningDoc dunningDoc = createDunningDocRecord();
		if (dunningContact != null)
		{
			dunningDoc.setC_Dunning_Contact_ID(dunningContact.getAD_User_ID());
			saveRecord(dunningDoc);
		}
		createDocLineSourceRecord(candidate, createDocLineRecord(dunningDoc));
		return dunningDoc;
	}

	private Optional<DocOutBoundRecipients> provide(final I_C_DunningDoc dunningDoc)
	{
		return dunningDocOutboundLogMailRecipientProvider.provideMailRecipient(
				DocOutboundLogMailRecipientRequest.builder()
						.recordRef(TableRecordReference.of(I_C_DunningDoc.Table_Name, dunningDoc.getC_DunningDoc_ID()))
						.clientId(ClientId.ofRepoId(dunningDoc.getAD_Client_ID()))
						.orgId(OrgId.ofRepoId(dunningDoc.getAD_Org_ID()))
						.build());
	}

	@Test
	public void dunningContactInactive_usesActiveBillContact()
	{
		final I_AD_User inactiveDunningContact = createContact("contactA_inactive", false, true);
		inactiveDunningContact.setIsDunningContact(true);
		saveRecord(inactiveDunningContact);
		final I_AD_User active = createContact("contactB_active", true, true);

		final Optional<DocOutBoundRecipients> result = provide(createDunningDocForInvoice(null, null, inactiveDunningContact));

		assertThat(result).isPresent();
		assertThat(result.get().getTo().getId().getRepoId()).isEqualTo(active.getAD_User_ID());
		assertThat(result.get().getTo().getEmailAddress()).isEqualTo("contactB_active@contact.test");
	}

	@Test
	public void commonInvoiceContactInactive_usesActiveBillContact()
	{
		final I_AD_User inactiveInvoiceContact = createContact("contactA_inactive", false, true);
		final I_AD_User active = createContact("contactB_active", true, true);

		final Optional<DocOutBoundRecipients> result = provide(createDunningDocForInvoice(inactiveInvoiceContact, null, null));

		assertThat(result).isPresent();
		assertThat(result.get().getTo().getId().getRepoId()).isEqualTo(active.getAD_User_ID());
		assertThat(result.get().getTo().getEmailAddress()).isEqualTo("contactB_active@contact.test");
	}

	// customer reference case - one location without e-mail, four contacts at it (one active), one inactive without location
	@Test
	public void referenceCase_noContacts_activeContact()
	{
		createContact("contactA_inactive", false, true); // alphabetically first
		final I_AD_User active = createContact("contactB_active", true, true);
		createContact("contactC_inactive", false, true);
		createContact("contactD_inactive", false, true);
		createContact("contactE_inactive_noLocation", false, false);

		final Optional<DocOutBoundRecipients> result = provide(createDunningDocForInvoice(null, null, null));

		assertThat(result).isPresent();
		assertThat(result.get().getTo().getId().getRepoId()).isEqualTo(active.getAD_User_ID());
		assertThat(result.get().getTo().getEmailAddress()).isEqualTo("contactB_active@contact.test");
	}

	@Test
	public void documentEMailOfInactiveContact_propagationOn_notUsed()
	{
		createSysConfigOrderEmailPropagation(I_C_Doc_Outbound_Log.Table_Name);
		createContact("contactA_inactive", false, true);
		final I_AD_User active = createContact("contactB_active", true, true);

		final Optional<DocOutBoundRecipients> result = provide(createDunningDocForInvoice(null, "contactA_inactive@contact.test", null));

		assertThat(result).isPresent();
		assertThat(result.get().getTo().getId().getRepoId()).isEqualTo(active.getAD_User_ID());
		assertThat(result.get().getTo().getEmailAddress()).isEqualTo("contactB_active@contact.test");
	}

	@Test
	public void documentEMailEqualsPartnerEMail_propagationOn_used()
	{
		createSysConfigOrderEmailPropagation(I_C_Doc_Outbound_Log.Table_Name);
		bPartnerRecord.setEMail("partner@contact.test");
		saveRecord(bPartnerRecord);
		final I_AD_User active = createContact("contactB_active", true, true);

		final Optional<DocOutBoundRecipients> result = provide(createDunningDocForInvoice(null, "partner@contact.test", null));

		assertThat(result).isPresent();
		assertThat(result.get().getTo().getId().getRepoId()).isEqualTo(active.getAD_User_ID());
		assertThat(result.get().getTo().getEmailAddress()).isEqualTo("partner@contact.test");
	}

	@Test
	public void allContactsInactive_noRecipient()
	{
		createContact("contactA_inactive", false, true);
		createContact("contactC_inactive", false, true);
		createContact("contactE_inactive_noLocation", false, false);

		final Optional<DocOutBoundRecipients> result = provide(createDunningDocForInvoice(null, null, null));

		assertThat(result).isEmpty();
	}

	@SuppressWarnings("SameParameterValue")
	private org.compiere.model.I_AD_User createUserRecord(final String eMail)
	{
		return createUserRecord(eMail, false);
	}

	@SuppressWarnings("SameParameterValue")
	private org.compiere.model.I_AD_User createUserRecord(final String eMail, boolean isDunningUser)
	{
		final org.compiere.model.I_AD_User userRecord = newInstance(I_AD_User.class);
		userRecord.setName("userRecord");
		userRecord.setEMail(eMail);
		userRecord.setC_BPartner_ID(bPartnerRecord.getC_BPartner_ID());
		userRecord.setIsDunningContact(isDunningUser);
		saveRecord(userRecord);
		return userRecord;
	}

	private I_C_Invoice createInvoiceRecord(@Nullable final org.compiere.model.I_AD_User userRecord, @Nullable final String invoiceEmail)
	{
		final I_C_Invoice invoiceRecord2 = newInstance(I_C_Invoice.class);
		invoiceRecord2.setC_BPartner_ID(bPartnerRecord.getC_BPartner_ID());
		invoiceRecord2.setC_BPartner_Location_ID(bPartnerLocationRecord.getC_BPartner_Location_ID());
		invoiceRecord2.setEMail(invoiceEmail);
		if (userRecord != null)
		{
			invoiceRecord2.setAD_User_ID(userRecord.getAD_User_ID());
		}
		saveRecord(invoiceRecord2);
		return invoiceRecord2;
	}

	private I_C_Dunning_Candidate createCandidateRecord(final I_C_Invoice invoiceRecord)
	{
		final I_C_Dunning_Candidate candidateRecord1 = newInstance(I_C_Dunning_Candidate.class);
		candidateRecord1.setRecord_ID(invoiceRecord.getC_Invoice_ID());
		candidateRecord1.setAD_Table_ID(getModelTableId(invoiceRecord));
		saveRecord(candidateRecord1);
		return candidateRecord1;
	}

	private I_C_DunningDoc createDunningDocRecord()
	{
		final I_C_DunningDoc dunningDocRecord = newInstance(I_C_DunningDoc.class);
		dunningDocRecord.setC_BPartner(bPartnerRecord);
		dunningDocRecord.setC_BPartner_Location(bPartnerLocationRecord);
		saveRecord(dunningDocRecord);
		return dunningDocRecord;
	}

	private I_C_DunningDoc_Line createDocLineRecord(final I_C_DunningDoc docRecord)
	{
		final I_C_DunningDoc_Line docLineRecord2 = newInstance(I_C_DunningDoc_Line.class);
		docLineRecord2.setC_DunningDoc(docRecord);
		saveRecord(docLineRecord2);
		return docLineRecord2;
	}

	private void createDocLineSourceRecord(final I_C_Dunning_Candidate candidateRecord, final I_C_DunningDoc_Line docLineRecord)
	{
		final I_C_DunningDoc_Line_Source docLineSourceRecord2 = newInstance(I_C_DunningDoc_Line_Source.class);
		docLineSourceRecord2.setC_Dunning_Candidate(candidateRecord);
		docLineSourceRecord2.setC_DunningDoc_Line(docLineRecord);
		saveRecord(docLineSourceRecord2);
	}

	private void createSysConfigOrderEmailPropagation(final String value)
	{
		final I_AD_SysConfig sysConfig = newInstance(I_AD_SysConfig.class);
		sysConfig.setName(OrderEmailPropagationSysConfigRepository.SYS_CONFIG_C_Order_Email_Propagation);
		sysConfig.setValue(value);
		saveRecord(sysConfig);
	}
}
