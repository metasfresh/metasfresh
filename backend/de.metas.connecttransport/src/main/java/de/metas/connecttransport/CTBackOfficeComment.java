package de.metas.connecttransport;

import de.metas.common.util.time.SystemTime;
import de.metas.i18n.AdMessageKey;
import de.metas.i18n.IMsgBL;
import de.metas.i18n.TranslatableStrings;
import de.metas.user.UserId;
import de.metas.user.api.IUserDAO;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.compiere.util.Env;

import java.util.Optional;

/**
 * The text of the comment a back-office action of Connect-Transport writes on the sales order: who, when, and the free text the user entered.
 */
@UtilityClass
public class CTBackOfficeComment
{
	/**
	 * @param message an AD_Message with {@code {0}} = the logged-in user (or "Connect-Transport" without one), {@code {1}} = date and time,
	 *                {@code {2}} = the free text
	 * @return the text in the language of the context
	 */
	@NonNull
	public static String build(@NonNull final AdMessageKey message, @NonNull final String freeText)
	{
		final Optional<UserId> userId = Env.getLoggedUserIdIfExists();
		final String userName = userId.map(Services.get(IUserDAO.class)::retrieveUserFullName).orElse("Connect-Transport");
		return Services.get(IMsgBL.class).getTranslatableMsgText(message, userName, TranslatableStrings.dateAndTime(SystemTime.asZonedDateTime()), freeText)
				.translate(Env.getADLanguageOrBaseLanguage());
	}
}
