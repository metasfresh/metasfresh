package de.metas.frontend_testing.i18n;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.metas.JsonObjectMapperHolder;
import de.metas.bpartner.service.OrgHasNoBPartnerLinkException;
import de.metas.i18n.ADLanguageList;
import de.metas.i18n.AdMessageKey;
import de.metas.i18n.ILanguageBL;
import de.metas.i18n.IMsgBL;
import de.metas.i18n.Language;
import de.metas.util.Services;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class FormatADMessageCommandTest
{
	private IMsgBL msgBL;
	private ILanguageBL languageBL;
	private ObjectMapper jsonMapper;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		msgBL = Services.get(IMsgBL.class);
		final ADLanguageList availableLanguages = ADLanguageList.builder()
				.addLanguage("en_US", "English", true)
				.addLanguage("de_DE", "Deutsch", false)
				.build();
		languageBL = new ILanguageBL()
		{
			@Override
			public ADLanguageList getAvailableLanguages()
			{
				return availableLanguages;
			}

			@Override
			public String getOrgAD_Language(final Properties ctx) throws OrgHasNoBPartnerLinkException
			{
				throw new UnsupportedOperationException();
			}

			@Override
			public String getOrgAD_Language(final Properties ctx, final int adOrgId) throws OrgHasNoBPartnerLinkException
			{
				throw new UnsupportedOperationException();
			}

			@Override
			public Language getOrgLanguage(final Properties ctx, final int adOrgId) throws OrgHasNoBPartnerLinkException
			{
				throw new UnsupportedOperationException();
			}
		};
		jsonMapper = JsonObjectMapperHolder.newJsonObjectMapper();
	}

	@Test
	public void formatsTheMessageWithItsParameters()
	{
		final FormatADMessageCommand.Response response = FormatADMessageCommand.builder()
				.msgBL(msgBL)
				.languageBL(languageBL)
				.request(FormatADMessageCommand.Request.builder().adMessage(AdMessageKey.of("Some.Message")).adLanguage("en_US").param("3").param("A-1, A-2").build())
				.build()
				.execute();

		assertThat(response.getText()).isEqualTo("Some.Message - 3, A-1, A-2");
	}

	@Test
	public void rejectsALanguageWhichIsNotAnAvailableADLanguage()
	{
		final FormatADMessageCommand command = FormatADMessageCommand.builder()
				.msgBL(msgBL)
				.languageBL(languageBL)
				.request(FormatADMessageCommand.Request.builder().adMessage(AdMessageKey.of("Some.Message")).adLanguage("xx_YY").build())
				.build();

		assertThatThrownBy(command::execute)
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("xx_YY");
	}

	@Test
	public void request_fromJson() throws Exception
	{
		final FormatADMessageCommand.Request request = jsonMapper.readValue("{\"adMessage\":\"Some.Message\",\"adLanguage\":\"de_DE\",\"params\":[\"3\",10]}", FormatADMessageCommand.Request.class);

		assertThat(request).isEqualTo(FormatADMessageCommand.Request.builder().adMessage(AdMessageKey.of("Some.Message")).adLanguage("de_DE").param("3").param(10).build());
	}
}
