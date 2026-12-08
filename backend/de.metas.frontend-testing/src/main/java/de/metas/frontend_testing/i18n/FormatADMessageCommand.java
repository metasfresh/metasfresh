package de.metas.frontend_testing.i18n;

import de.metas.i18n.ADLanguageList;
import de.metas.i18n.AdMessageKey;
import de.metas.i18n.ILanguageBL;
import de.metas.i18n.IMsgBL;
import lombok.Builder;
import lombok.NonNull;
import lombok.Singular;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import org.adempiere.exceptions.AdempiereException;

import java.util.List;

/**
 * Formats an {@code AD_Message} with parameters in the given language, as a user message is built.
 */
@Builder
public class FormatADMessageCommand
{
	@NonNull private final IMsgBL msgBL;
	@NonNull private final ILanguageBL languageBL;

	@NonNull private final Request request;

	@Value
	@Builder
	@Jacksonized
	public static class Request
	{
		@NonNull AdMessageKey adMessage;
		@NonNull String adLanguage;
		@NonNull @Singular List<Object> params;
	}

	@Value
	public static class Response
	{
		@NonNull String text;
	}

	public Response execute()
	{
		final String adLanguage = resolveAvailableADLanguage(request.getAdLanguage());
		return new Response(msgBL.getTranslatableMsgText(request.getAdMessage(), request.getParams().toArray()).translate(adLanguage));
	}

	/**
	 * Returns the AD_Language from the DB-backed list of available languages, never the raw request value:
	 * an unvalidated string would end up in the static {@code Language} cache and in SQL built from the session language.
	 */
	private String resolveAvailableADLanguage(@NonNull final String requestedADLanguage)
	{
		final ADLanguageList availableLanguages = languageBL.getAvailableLanguages();
		return availableLanguages.getAD_Languages().stream()
				.filter(requestedADLanguage::equals)
				.findFirst()
				.orElseThrow(() -> new AdempiereException("Unknown AD_Language `" + requestedADLanguage + "`. Available: " + availableLanguages.getAD_Languages()));
	}
}
