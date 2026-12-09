package de.metas.letters.model;

import de.metas.letters.model.MADBoilerPlate.BoilerPlateContext;
import de.metas.letters.model.MADBoilerPlate.SourceDocument;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_C_BPartner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The WebUI e-mail composer must never pre-fill an inactive contact.
 */
public class MADBoilerPlate_CreateEditorContextTest
{
	private I_C_BPartner bpartner;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();

		bpartner = newInstance(I_C_BPartner.class);
		saveRecord(bpartner);
	}

	private I_AD_User createContact(final String email, final boolean isActive, final boolean isDefaultContact, final int ccUserId)
	{
		final I_AD_User user = newInstance(I_AD_User.class);
		user.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		user.setEMail(email);
		user.setIsActive(isActive);
		user.setIsDefaultContact(isDefaultContact);
		user.setCC_User_ID(ccUserId);
		saveRecord(user);
		return user;
	}

	private SourceDocument sourceDocument(final int adUserId)
	{
		return new SourceDocument()
		{
			@Override
			public boolean hasFieldValue(final String fieldName)
			{
				return getFieldValue(fieldName) != null;
			}

			@Override
			public Object getFieldValue(final String fieldName)
			{
				if ("AD_User_ID".equals(fieldName) && adUserId > 0)
				{
					return adUserId;
				}
				if ("C_BPartner_ID".equals(fieldName))
				{
					return bpartner.getC_BPartner_ID();
				}
				return null;
			}
		};
	}

	@Test
	public void storedDocumentContactInactive_prefillsActiveContact()
	{
		final I_AD_User inactive = createContact("inactive@example.com", false, false, -1);
		final I_AD_User active = createContact("active@example.com", true, true, -1);

		final BoilerPlateContext context = MADBoilerPlate.createEditorContext(sourceDocument(inactive.getAD_User_ID()));

		assertThat(context.getAD_User_ID()).isEqualTo(active.getAD_User_ID());
		assertThat(context.getEMail()).isEqualTo("active@example.com");
	}

	@Test
	public void defaultPick_referenceCase_skipsInactive()
	{
		createContact("inactive-default@example.com", false, true, -1);
		final I_AD_User active = createContact("active@example.com", true, false, -1);

		final BoilerPlateContext context = MADBoilerPlate.createEditorContext(sourceDocument(-1));

		assertThat(context.getAD_User_ID()).isEqualTo(active.getAD_User_ID());
		assertThat(context.getEMail()).isEqualTo("active@example.com");
	}

	@Test
	public void ccUserInactive_noCc()
	{
		final I_AD_User inactiveCc = createContact("cc-inactive@example.com", false, false, -1);
		final I_AD_User active = createContact("active@example.com", true, true, inactiveCc.getAD_User_ID());

		final BoilerPlateContext context = MADBoilerPlate.createEditorContext(sourceDocument(-1));

		assertThat(context.getAD_User_ID()).isEqualTo(active.getAD_User_ID());
		assertThat(context.getCC_User_ID()).isNull();
	}

	@Test
	public void storedActiveContact_ccUserInactive_keepsStoredContactAndNoCc()
	{
		final I_AD_User inactiveCc = createContact("cc-inactive@example.com", false, false, -1);
		final I_AD_User stored = createContact("stored@example.com", true, false, inactiveCc.getAD_User_ID());
		createContact("default@example.com", true, true, -1);

		final BoilerPlateContext context = MADBoilerPlate.createEditorContext(sourceDocument(stored.getAD_User_ID()));

		assertThat(context.getAD_User_ID()).isEqualTo(stored.getAD_User_ID());
		assertThat(context.getEMail()).isEqualTo("stored@example.com");
		assertThat(context.getCC_User_ID()).isNull();
	}

	@Test
	public void allContactsInactive_noTo()
	{
		final I_AD_User inactive = createContact("inactive@example.com", false, true, -1);

		final BoilerPlateContext context = MADBoilerPlate.createEditorContext(sourceDocument(inactive.getAD_User_ID()));

		assertThat(context.getAD_User_ID()).isNull();
		assertThat(context.getEMail()).isNull();
	}
}
