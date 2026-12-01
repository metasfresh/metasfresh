package de.metas.bpartner.service.impl;

import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.service.IBPartnerBL;
import de.metas.user.UserId;
import de.metas.user.UserRepository;
import de.metas.util.Services;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Contact presets (location contact, ship contact) and the active-contact helpers must never pick an inactive contact.
 */
public class BPartnerBL_ActiveContactTests
{
	private I_C_BPartner bpartner;
	private I_C_BPartner_Location location;
	private BPartnerBL bpartnerBL;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();

		bpartner = newInstance(I_C_BPartner.class);
		saveRecord(bpartner);

		location = newInstance(I_C_BPartner_Location.class);
		location.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		location.setIsShipToDefault(true);
		saveRecord(location);

		bpartnerBL = new BPartnerBL(new UserRepository());
		Services.registerService(IBPartnerBL.class, bpartnerBL);
	}

	private I_AD_User contact(final String name, final boolean active, final boolean atLocation)
	{
		final I_AD_User user = newInstance(I_AD_User.class);
		user.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		user.setName(name);
		user.setIsActive(active);
		if (atLocation)
		{
			user.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
		}
		saveRecord(user);
		return user;
	}

	private static UserId userId(final I_AD_User user)
	{
		return UserId.ofRepoId(user.getAD_User_ID());
	}

	@Test
	public void isActiveContact_inactive_false()
	{
		final I_AD_User inactive = contact("A", false, true);
		assertThat(bpartnerBL.isActiveContact(userId(inactive))).isFalse();
	}

	@Test
	public void isActiveContact_active_true()
	{
		final I_AD_User active = contact("A", true, true);
		assertThat(bpartnerBL.isActiveContact(userId(active))).isTrue();
	}

	@Test
	public void retrieveActiveContacts_skipsInactive_keepsOrder()
	{
		final I_AD_User a = contact("A", true, true);
		contact("B", false, true);
		final I_AD_User c = contact("C", true, true);
		contact("D", false, false);

		final List<Integer> ids = bpartnerBL.retrieveActiveContacts(bpartner)
				.stream().map(I_AD_User::getAD_User_ID).collect(Collectors.toList());

		assertThat(ids).containsExactly(a.getAD_User_ID(), c.getAD_User_ID());
	}

	@Test
	public void retrieveUserForLoc_contactAtLocationInactive_returnsActiveAtLocation()
	{
		contact("A", false, true);
		final I_AD_User b = contact("B", true, true);

		final I_AD_User result = bpartnerBL.retrieveUserForLoc(location);

		assertThat(result).isNotNull();
		assertThat(result.getAD_User_ID()).isEqualTo(b.getAD_User_ID());
	}

	@Test
	public void retrieveUserForLoc_onlyInactiveAtLocation_returnsActiveDefaultElsewhere()
	{
		contact("A", false, true);
		final I_AD_User elsewhere = contact("B", true, false);

		final I_AD_User result = bpartnerBL.retrieveUserForLoc(location);

		assertThat(result).isNotNull();
		assertThat(result.getAD_User_ID()).isEqualTo(elsewhere.getAD_User_ID());
	}

	@Test
	public void retrieveShipContact_firstContactInactive_returnsActive()
	{
		contact("A", false, true);
		final I_AD_User b = contact("B", true, true);

		final I_AD_User result = bpartnerBL.retrieveShipContact(bpartner);

		assertThat(result).isNotNull();
		assertThat(result.getAD_User_ID()).isEqualTo(b.getAD_User_ID());
	}

	@Test
	public void retrieveUserForLoc_allInactive_returnsNull()
	{
		contact("A", false, true);
		contact("B", false, false);

		assertThat(bpartnerBL.retrieveUserForLoc(location)).isNull();
	}

	private I_AD_User contactWithEMail(final String eMail, final boolean active)
	{
		final I_AD_User user = newInstance(I_AD_User.class);
		user.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		user.setName("contact");
		user.setEMail(eMail);
		user.setIsActive(active);
		saveRecord(user);
		return user;
	}

	private I_C_BPartner_Location locationWithEMail(final String eMail, final boolean active)
	{
		final I_C_BPartner_Location loc = newInstance(I_C_BPartner_Location.class);
		loc.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		loc.setEMail(eMail);
		loc.setIsActive(active);
		saveRecord(loc);
		return loc;
	}

	private BPartnerId bpartnerId()
	{
		return BPartnerId.ofRepoId(bpartner.getC_BPartner_ID());
	}

	@Test
	public void eMailOfInactiveContactOnly_isRejected()
	{
		contactWithEMail("old@example.org", false);
		assertThat(bpartnerBL.isEMailOfInactiveContactOrLocationOnly(bpartnerId(), "old@example.org")).isTrue();
	}

	@Test
	public void eMailOfInactiveLocationOnly_isRejected()
	{
		locationWithEMail("oldloc@example.org", false);
		assertThat(bpartnerBL.isEMailOfInactiveContactOrLocationOnly(bpartnerId(), "oldloc@example.org")).isTrue();
	}

	@Test
	public void eMailShared_activeAndInactiveContact_isUsable()
	{
		contactWithEMail("shared@example.org", false);
		contactWithEMail("shared@example.org", true);
		assertThat(bpartnerBL.isEMailOfInactiveContactOrLocationOnly(bpartnerId(), "shared@example.org")).isFalse();
	}

	@Test
	public void eMailOfInactiveContactAndActiveLocation_isUsable()
	{
		contactWithEMail("mix@example.org", false);
		locationWithEMail("mix@example.org", true);
		assertThat(bpartnerBL.isEMailOfInactiveContactOrLocationOnly(bpartnerId(), "mix@example.org")).isFalse();
	}

	@Test
	public void eMailOfInactiveContactEqualsPartnerEMail_isUsable()
	{
		bpartner.setEMail("partner@example.org");
		saveRecord(bpartner);
		contactWithEMail("partner@example.org", false);
		assertThat(bpartnerBL.isEMailOfInactiveContactOrLocationOnly(bpartnerId(), "partner@example.org")).isFalse();
	}

	@Test
	public void eMailUnknownToPartner_isUsable()
	{
		contactWithEMail("old@example.org", false);
		assertThat(bpartnerBL.isEMailOfInactiveContactOrLocationOnly(bpartnerId(), "other@example.org")).isFalse();
	}

	@Test
	public void eMailDiffersOnlyInCaseAndBlanks_isRejected()
	{
		contactWithEMail("old@example.org", false);
		assertThat(bpartnerBL.isEMailOfInactiveContactOrLocationOnly(bpartnerId(), "  Old@Example.ORG ")).isTrue();
	}

	@Test
	public void eMailOfInactiveLocationDiffersOnlyInCaseAndBlanks_isRejected()
	{
		locationWithEMail("oldloc@example.org", false);
		assertThat(bpartnerBL.isEMailOfInactiveContactOrLocationOnly(bpartnerId(), "  OldLoc@Example.ORG ")).isTrue();
	}

	@Test
	public void eMailOfInactiveContactDiffersOnlyInCaseAndBlanksFromPartnerEMail_isUsable()
	{
		bpartner.setEMail("Partner@Example.org");
		saveRecord(bpartner);
		contactWithEMail("partner@example.org", false);
		assertThat(bpartnerBL.isEMailOfInactiveContactOrLocationOnly(bpartnerId(), "  PARTNER@example.ORG ")).isFalse();
	}

	@Test
	public void blankEMail_notRejected()
	{
		contactWithEMail("old@example.org", false);
		assertThat(bpartnerBL.isEMailOfInactiveContactOrLocationOnly(bpartnerId(), null)).isFalse();
		assertThat(bpartnerBL.isEMailOfInactiveContactOrLocationOnly(bpartnerId(), "  ")).isFalse();
	}
}
