package de.metas.frontend_testing.i18n;

import de.metas.i18n.AdMessageKey;
import de.metas.i18n.IMsgBL;
import lombok.Builder;
import lombok.NonNull;
import lombok.Singular;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import java.util.List;

/**
 * Formats an {@code AD_Message} with parameters in the given language, as a user message is built.
 */
@Builder
public class FormatADMessageCommand
{
	@NonNull private final IMsgBL msgBL;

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
		return new Response(msgBL.getTranslatableMsgText(request.getAdMessage(), request.getParams().toArray()).translate(request.getAdLanguage()));
	}
}
