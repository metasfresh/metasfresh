package de.metas.letters.report;

import de.metas.callcenter.model.I_R_Group_Prospect;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_C_BPartner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Marketing mail to a group must skip inactive member contacts and inactive group memberships.
 */
public class AD_BoilderPlate_SendToGroupTest
{
	private static final int GROUP_ID = 540001;

	private I_C_BPartner bpartner;
	private I_AD_User activeContact;
	private I_AD_User inactiveContact;
	/** active contact of the same partner as {@link #inactiveContact}, with a valid e-mail */
	private I_AD_User otherActiveContact;

	private I_R_Group_Prospect memberOfActiveContact;
	private I_R_Group_Prospect memberOfInactiveContact;
	private I_R_Group_Prospect memberWithoutContact;
	private I_R_Group_Prospect inactiveMembershipOfActiveContact;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();

		bpartner = newInstance(I_C_BPartner.class);
		saveRecord(bpartner);

		activeContact = createContact("active@example.com", true);
		inactiveContact = createContact("inactive@example.com", false);
		otherActiveContact = createContact("other-active@example.com", true);

		memberOfActiveContact = createMember(activeContact.getAD_User_ID(), true);
		memberOfInactiveContact = createMember(inactiveContact.getAD_User_ID(), true);
		memberWithoutContact = createMember(-1, true);
		inactiveMembershipOfActiveContact = createMember(activeContact.getAD_User_ID(), false);
	}

	private I_AD_User createContact(final String email, final boolean isActive)
	{
		final I_AD_User user = newInstance(I_AD_User.class);
		user.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		user.setName(email);
		user.setEMail(email);
		user.setIsActive(isActive);
		saveRecord(user);
		return user;
	}

	private I_R_Group_Prospect createMember(final int adUserId, final boolean isActive)
	{
		final I_R_Group_Prospect member = newInstance(I_R_Group_Prospect.class);
		member.setR_Group_ID(GROUP_ID);
		member.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		if (adUserId > 0)
		{
			member.setAD_User_ID(adUserId);
		}
		member.setIsActive(isActive);
		saveRecord(member);
		return member;
	}

	@Test
	public void memberContactActive_notSkipped()
	{
		assertThat(AD_BoilderPlate_SendToGroup.getSkipReasonOrNull(memberOfActiveContact)).isNull();
	}

	@Test
	public void memberContactInactive_skipped_reasonNamesContact()
	{
		assertThat(AD_BoilderPlate_SendToGroup.getSkipReasonOrNull(memberOfInactiveContact))
				.contains("inactive@example.com")
				.contains("AD_User_ID=" + inactiveContact.getAD_User_ID())
				.contains("is inactive");
	}

	@Test
	public void memberWithoutContact_notSkipped_composerFallbackApplies()
	{
		assertThat(AD_BoilderPlate_SendToGroup.getSkipReasonOrNull(memberWithoutContact)).isNull();
	}

	@Test
	public void membershipInactive_skipped_reasonNamesMembership()
	{
		assertThat(AD_BoilderPlate_SendToGroup.getSkipReasonOrNull(inactiveMembershipOfActiveContact))
				.contains("group membership is inactive")
				.contains("R_Group_ID=" + GROUP_ID)
				.contains("AD_User_ID=" + activeContact.getAD_User_ID())
				.contains("C_BPartner_ID=" + bpartner.getC_BPartner_ID());
	}

	@Test
	public void sendOrSkip_activeMember_notifierCalled_returnsTrue()
	{
		final List<I_R_Group_Prospect> notified = new ArrayList<>();
		final List<String> log = new ArrayList<>();

		final boolean result = AD_BoilderPlate_SendToGroup.sendOrSkip(memberOfActiveContact, m -> notified.add(m), log::add);

		assertThat(result).isTrue();
		assertThat(notified).containsExactly(memberOfActiveContact);
		assertThat(log).isEmpty();
	}

	@Test
	public void sendOrSkip_inactiveMember_notifierNeverCalled_logNamesContact_returnsFalse()
	{
		final List<I_R_Group_Prospect> notified = new ArrayList<>();
		final List<String> log = new ArrayList<>();

		final boolean result = AD_BoilderPlate_SendToGroup.sendOrSkip(memberOfInactiveContact, m -> notified.add(m), log::add);

		// the notifier is the only path to the composer, and thus to the other active contact of the partner
		assertThat(result).isFalse();
		assertThat(notified).isEmpty();
		assertThat(log).hasSize(1);
		assertThat(log.get(0)).contains("inactive@example.com").contains("is inactive");
		assertThat(otherActiveContact.isActive()).isTrue();
	}

	@Test
	public void sendOrSkip_memberWithoutContact_notifierCalled()
	{
		final List<I_R_Group_Prospect> notified = new ArrayList<>();
		final List<String> log = new ArrayList<>();

		final boolean result = AD_BoilderPlate_SendToGroup.sendOrSkip(memberWithoutContact, m -> notified.add(m), log::add);

		assertThat(result).isTrue();
		assertThat(notified).containsExactly(memberWithoutContact);
		assertThat(log).isEmpty();
	}

	@Test
	public void sendOrSkip_inactiveMembership_notifierNeverCalled_logNamesMembership_returnsFalse()
	{
		final List<I_R_Group_Prospect> notified = new ArrayList<>();
		final List<String> log = new ArrayList<>();

		final boolean result = AD_BoilderPlate_SendToGroup.sendOrSkip(inactiveMembershipOfActiveContact, m -> notified.add(m), log::add);

		assertThat(result).isFalse();
		assertThat(notified).isEmpty();
		assertThat(log).hasSize(1);
		assertThat(log.get(0)).contains("group membership is inactive");
	}
}
