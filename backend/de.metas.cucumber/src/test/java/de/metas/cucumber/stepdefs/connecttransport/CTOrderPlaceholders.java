package de.metas.cucumber.stepdefs.connecttransport;

import de.metas.cucumber.stepdefs.order.C_Order_StepDefData;
import lombok.NonNull;
import lombok.experimental.UtilityClass;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The {@code {order:<identifier>}} placeholder of the Connect-Transport steps: the document number of that order. */
@UtilityClass
class CTOrderPlaceholders
{
	private static final Pattern ORDER_PLACEHOLDER = Pattern.compile("\\{order:([^}]+)}");

	static String resolve(@NonNull final String text, @NonNull final C_Order_StepDefData orderTable)
	{
		final Matcher matcher = ORDER_PLACEHOLDER.matcher(text);
		final StringBuffer result = new StringBuffer();
		while (matcher.find())
		{
			matcher.appendReplacement(result, Matcher.quoteReplacement(orderTable.get(matcher.group(1)).getDocumentNo()));
		}
		matcher.appendTail(result);
		return result.toString();
	}
}
