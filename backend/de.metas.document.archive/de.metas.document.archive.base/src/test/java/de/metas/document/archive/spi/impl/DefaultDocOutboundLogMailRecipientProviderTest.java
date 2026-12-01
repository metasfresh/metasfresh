package de.metas.document.archive.spi.impl;

import de.metas.bpartner.service.IBPartnerBL;
import de.metas.bpartner.service.impl.BPartnerBL;
import de.metas.document.archive.mailrecipient.DocOutBoundRecipientService;
import de.metas.document.archive.mailrecipient.DocOutBoundRecipients;
import de.metas.document.archive.mailrecipient.impl.DefaultDocOutboundLogMailRecipientProvider;
import de.metas.email.MailService;
import de.metas.user.UserRepository;
import de.metas.util.Services;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

public class DefaultDocOutboundLogMailRecipientProviderTest
{
	private DefaultDocOutboundLogMailRecipientProvider provider;

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();

		final BPartnerBL bpartnerBL = new BPartnerBL(new UserRepository());
		Services.registerService(IBPartnerBL.class, bpartnerBL);

		provider = new DefaultDocOutboundLogMailRecipientProvider(
				new DocOutBoundRecipientService(bpartnerBL),
				MailService.newInstanceForUnitTesting());
	}

	private I_AD_User createUser(final boolean active)
	{
		final I_AD_User user = newInstance(I_AD_User.class);
		user.setName("mailboxUser");
		user.setEMail("mailboxUser@contact.test");
		user.setIsActive(active);
		saveRecord(user);
		return user;
	}

	// TC3f
	@Test
	void userColumnHoldsInactiveUser_noRecipient()
	{
		final I_AD_User inactive = createUser(false);

		assertThat(provider.provideRecipientForUserRepoId(inactive.getAD_User_ID())).isEmpty();
	}

	@Test
	void userColumnHoldsActiveUser_recipient()
	{
		final I_AD_User active = createUser(true);

		final Optional<DocOutBoundRecipients> result = provider.provideRecipientForUserRepoId(active.getAD_User_ID());

		assertThat(result).isPresent();
		assertThat(result.get().getTo().getId().getRepoId()).isEqualTo(active.getAD_User_ID());
		assertThat(result.get().getTo().getEmailAddress()).isEqualTo("mailboxUser@contact.test");
	}

	@Test
	void nullUserRepoId_noRecipient()
	{
		assertThat(provider.provideRecipientForUserRepoId(null)).isEmpty();
	}

	@Test
	void negativeUserRepoId_noRecipient()
	{
		assertThat(provider.provideRecipientForUserRepoId(-1)).isEmpty();
	}

	@Test
	void zeroUserRepoId_noRecipient()
	{
		assertThat(provider.provideRecipientForUserRepoId(0)).isEmpty();
	}
}
