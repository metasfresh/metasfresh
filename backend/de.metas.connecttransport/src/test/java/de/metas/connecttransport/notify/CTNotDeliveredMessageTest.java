package de.metas.connecttransport.notify;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/** The texts of the notification "orders re-entered after Connect-Transport reported them not delivered", as the migration ships them. */
public class CTNotDeliveredMessageTest
{
	private static final Path MIGRATION_FILE = Paths.get("src/main/sql/postgresql/system/99-de.metas.connecttransport", "5841820_CT_message_orders_not_delivered.sql");

	@Test
	public void messageKey_isTheOneTheNotifierUses()
	{
		assertThat(CTNotifier.MSG_OrdersNotDelivered.toAD_Message()).isEqualTo("de.metas.connecttransport.OrdersNotDelivered");
		assertThat(sql()).contains("'" + CTNotifier.MSG_OrdersNotDelivered.toAD_Message() + "'");
	}

	@Test
	public void germanText_listsTheOrders_withoutAnEmptyRemainderPart()
	{
		final String german = germanText();

		assertThat(german).isEqualTo("Connect-Transport hat Stopps als nicht zugestellt gemeldet, die Aufträge werden wieder eingeplant: {0}");
		assertThat(german).doesNotContain("Restmengen");
	}

	@Test
	public void englishText_isShipped_inTheSameParameterShape()
	{
		final Matcher matcher = Pattern.compile("MsgText = '([^']*)'[^;]*AD_Language = 'en_US' AND AD_Message_ID = 546102", Pattern.DOTALL).matcher(sql());

		assertThat(matcher.find()).isTrue();
		assertThat(matcher.group(1)).isEqualTo("Connect-Transport reported stops as not delivered, the orders are planned again: {0}");
	}

	@Test
	public void noEmDash()
	{
		assertThat(sql()).doesNotContain("\u2014");
	}

	private static String germanText()
	{
		final Matcher matcher = Pattern.compile("VALUES \\(0, 0, 546102.*?'de\\.metas\\.connecttransport', 'Y', '([^']*)'", Pattern.DOTALL).matcher(sql());
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}

	private static String sql()
	{
		try
		{
			return new String(Files.readAllBytes(MIGRATION_FILE), StandardCharsets.UTF_8);
		}
		catch (final IOException ex)
		{
			throw new AssertionError("Cannot read " + MIGRATION_FILE.toAbsolutePath(), ex);
		}
	}
}
