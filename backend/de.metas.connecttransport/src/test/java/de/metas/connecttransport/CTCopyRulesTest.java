package de.metas.connecttransport;

import com.google.common.base.Splitter;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.cache.CCache;
import de.metas.cache.CacheMgt;
import de.metas.copy_with_details.template.CopyTemplate;
import de.metas.copy_with_details.template.CopyTemplateService;
import de.metas.security.TableAccessLevel;
import org.adempiere.ad.column.AdColumnId;
import org.adempiere.ad.table.api.AdTableId;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Order;
import org.compiere.model.POInfo;
import org.compiere.model.POInfoColumn;
import org.compiere.model.copy.ColumnCloningStrategy;
import org.compiere.model.copy.TableCloningEnabled;
import org.compiere.model.copy.TableDownlineCloningStrategy;
import org.compiere.model.copy.TableWhenChildCloningStrategy;
import org.compiere.model.copy.ValueToCopyType;
import org.compiere.util.DisplayType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Copy rules of the Connect-Transport columns: which values follow a copied record and which are reset.
 * <p>
 * The copy decisions are taken by {@link CopyTemplateService} (the record-copy support behind {@code CopyRecordFactory}
 * / {@code GeneralCopyRecordSupport}), from the {@code AD_Column.CloningStrategy} of the table's {@link POInfo}.
 * A unit test has no application dictionary, hence the POInfos are registered by reflection; the reset columns
 * (CloningStrategy {@code SK}) are not declared here but parsed from the module's migrations (the {@code AD_Column} INSERT rows and
 * the later {@code UPDATE}s), so the migration is what this test pins. All other CT columns keep the default strategy (Auto) and are copied.
 * <p>
 * The lock flag of the shipment schedule was created by this module's migration and then renamed by a core (swat) migration, which
 * keeps the {@code AD_Column} and so its CloningStrategy; the parsed column names follow that rename.
 */
public class CTCopyRulesTest
{
	private static final Path SQL_DIR = Paths.get("src/main/sql/postgresql/system/99-de.metas.connecttransport");
	/** The core migration which renames this module's lock flag to its carrier-neutral name. */
	private static final Path LOCK_RENAME_SQL = Paths.get("../de.metas.swat/de.metas.swat.base/src/main/sql/postgresql/system/48-de.metas.inoutcandidate/5842130_M_ShipmentSchedule_IsDeliveryDataLocked.sql");
	private static final Pattern RENAME_COLUMN = Pattern.compile("ALTER\\s+TABLE\\s+(\\w+)\\s+RENAME\\s+COLUMN\\s+(\\w+)\\s+TO\\s+(\\w+)", Pattern.CASE_INSENSITIVE);
	private static final Pattern RESET_UPDATE = Pattern.compile(
			"SET\\s+CloningStrategy\\s*=\\s*'SK'.*?TableName\\s*=\\s*'(\\w+)'\\s*\\)\\s*AND\\s+ColumnName\\s+IN\\s*\\(([^)]*)\\)",
			Pattern.DOTALL);
	/** A quoted literal or a comment; matched together, so that neither is found inside the other. */
	private static final Pattern LITERAL_OR_COMMENT = Pattern.compile("('(?:[^']|'')*')|--[^\\n]*|/\\*.*?\\*/", Pattern.DOTALL);
	private static final Pattern COLUMN_INSERT = Pattern.compile("INSERT\\s+INTO\\s+AD_Column\\s*\\(([^)]*)\\)\\s*(VALUES|SELECT)\\s*", Pattern.CASE_INSENSITIVE);
	private static final Pattern COLUMN_INSERT_START = Pattern.compile("INSERT\\s+INTO\\s+AD_Column\\b", Pattern.CASE_INSENSITIVE);
	/** The tables the module's migrations add a reset column to, by {@code AD_Table_ID} as written in the INSERT rows. */
	private static final Map<String, String> TABLE_NAMES_BY_ID = ImmutableMap.of(
			"190", "M_Warehouse",
			"500221", "M_ShipmentSchedule",
			"540609", "M_Tour_Instance",
			"542259", "M_Delivery_Planning");

	private CopyTemplateService copyTemplateService;
	private Map<String, Set<String>> resetColumnsByTable;

	@BeforeEach
	public void init() throws Exception
	{
		AdempiereTestHelper.get().init();
		resetColumnsByTable = parseResetColumns();

		final List<POInfo> poInfos = ImmutableList.of(
				poInfo("C_BPartner_Location", 540101, "C_BPartner_Location_ID",
						parentColumns("C_BPartner_ID"),
						I_C_BPartner_Location.COLUMNNAME_DeliveryInfo),
				poInfo("C_BPartner", 540102, "C_BPartner_ID",
						ImmutableSet.of()),
				poInfo("C_Order", 540103, "C_Order_ID",
						ImmutableSet.of(),
						I_C_Order.COLUMNNAME_TourType),
				poInfo("CT_DepotTimeWindow", 540105, "CT_DepotTimeWindow_ID",
						ImmutableSet.of(),
						"CT_TimeEarliest", "CT_TimeLatest", "M_Tour_ID", "M_Warehouse_ID"),
				poInfo("M_Shipper", 540106, "M_Shipper_ID",
						ImmutableSet.of(),
						"OrderCutOffTime", "OrderTransmissionStartTime"),
				poInfo("M_Warehouse", 540107, "M_Warehouse_ID", ImmutableSet.of(), "CarrierPlaceId"),
				poInfo("M_Tour_Instance", 540108, "M_Tour_Instance_ID", ImmutableSet.of(), "CT_FinalSentAt"),
				poInfo("M_ShipmentSchedule", 540109, "M_ShipmentSchedule_ID", ImmutableSet.of(), "IsDeliveryDataLocked"),
				poInfo("M_Delivery_Planning", 540110, "M_Delivery_Planning_ID", ImmutableSet.of(),
						"CT_AssignedReceivedAt", "CT_DeliveryDate", "CT_ETA_Arrived", "CT_ETA_Done", "CT_LastEventAt", "CT_PickingReleasedAt", "CT_ReEntryFromRunDate", "CT_ResultAt", "CT_ResultCode",
						"CT_RunDate", "CT_Send_ID", "CT_Status", "CT_StopKey", "CT_StopSeqNo", "CT_Tour_ID", "CT_TourType", "IsCT_FinalSent"));
		registerPOInfos(poInfos);

		final Constructor<CopyTemplateService> constructor = CopyTemplateService.class.getDeclaredConstructor(Optional.class);
		constructor.setAccessible(true);
		copyTemplateService = constructor.newInstance(Optional.empty());
	}

	@AfterEach
	public void cleanUp()
	{
		CacheMgt.get().reset(); // drop the test POInfos
	}

	@Test
	public void bpartnerLocation_ctColumnsFollowTheCopy()
	{
		final CopyTemplate template = template("C_BPartner_Location");
		assertCopied(template,
				I_C_BPartner_Location.COLUMNNAME_DeliveryInfo);
	}

	@Test
	public void order_tourTypeOverrideFollowsTheCopy()
	{
		assertCopied(template("C_Order"), I_C_Order.COLUMNNAME_TourType);
	}

	@Test
	public void shipperSettings_followTheCopy()
	{
		assertCopied(template("M_Shipper"), "OrderCutOffTime", "OrderTransmissionStartTime");
	}

	@Test
	public void depotTimeWindow_followsTheCopy()
	{
		assertCopied(template("CT_DepotTimeWindow"), "CT_TimeEarliest", "CT_TimeLatest");
	}

	@Test
	public void resetColumns_areNotCarriedToACopy()
	{
		assertReset(template("M_Warehouse"), "CarrierPlaceId");
		assertReset(template("M_Tour_Instance"), "CT_FinalSentAt");
		assertReset(template("M_ShipmentSchedule"), "IsDeliveryDataLocked");
		assertReset(template("M_Delivery_Planning"),
				"CT_AssignedReceivedAt", "CT_DeliveryDate", "CT_ETA_Arrived", "CT_ETA_Done", "CT_LastEventAt", "CT_PickingReleasedAt", "CT_ReEntryFromRunDate", "CT_ResultAt", "CT_ResultCode",
				"CT_RunDate", "CT_Send_ID", "CT_Status", "CT_StopKey", "CT_StopSeqNo", "CT_Tour_ID", "CT_TourType", "IsCT_FinalSent");
	}

	/**
	 * The reset guard of the tables that are not copyable today: pins the exact CloningStrategy = 'SK' set the migration writes.
	 */
	@Test
	public void migrationSetsExactlyTheResetColumnsToSkip()
	{
		assertThat(resetColumnsByTable.keySet()).containsExactlyInAnyOrder("M_Warehouse", "M_Tour_Instance", "M_ShipmentSchedule", "M_Delivery_Planning");
		assertThat(resetColumnsByTable.get("M_Warehouse")).containsExactly("CarrierPlaceId");
		assertThat(resetColumnsByTable.get("M_Tour_Instance")).containsExactly("CT_FinalSentAt");
		assertThat(resetColumnsByTable.get("M_ShipmentSchedule")).containsExactly("IsDeliveryDataLocked");
		assertThat(resetColumnsByTable.get("M_Delivery_Planning")).containsExactlyInAnyOrder(
				"CT_AssignedReceivedAt", "CT_DeliveryDate", "CT_ETA_Arrived", "CT_ETA_Done", "CT_LastEventAt", "CT_PickingReleasedAt", "CT_ReEntryFromRunDate", "CT_ResultAt", "CT_ResultCode",
				"CT_RunDate", "CT_Send_ID", "CT_Status", "CT_StopKey", "CT_StopSeqNo", "CT_Tour_ID", "CT_TourType", "IsCT_FinalSent");
	}

	// ------------------------------------------------------------------------------------------------------------------------------------

	private CopyTemplate template(final String tableName)
	{
		return copyTemplateService.getCopyTemplate(POInfo.getPOInfoNotNull(tableName));
	}

	private static void assertCopied(final CopyTemplate template, final String... columnNames)
	{
		for (final String columnName : columnNames)
		{
			assertThat(template.getValueToCopyType(columnName)).as("%s.%s", template.getTableName(), columnName).contains(ValueToCopyType.DIRECT_COPY);
		}
	}

	private static void assertReset(final CopyTemplate template, final String... columnNames)
	{
		for (final String columnName : columnNames)
		{
			assertThat(template.getValueToCopyType(columnName)).as("%s.%s", template.getTableName(), columnName).contains(ValueToCopyType.SKIP);
		}
	}

	private Map<String, Set<String>> parseResetColumns() throws IOException
	{
		final Map<String, Set<String>> result = new HashMap<>();
		final List<Path> files = new ArrayList<>();
		try (DirectoryStream<Path> stream = Files.newDirectoryStream(SQL_DIR, "*.sql"))
		{
			stream.forEach(files::add);
		}
		assertThat(files).as("migrations in " + SQL_DIR.toAbsolutePath()).isNotEmpty();

		// every migration of the module may set CloningStrategy = 'SK' on a column of a copyable table
		for (final Path file : files)
		{
			final String sql = stripComments(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
			addResetColumnsOfInserts(sql, result);

			final Matcher matcher = RESET_UPDATE.matcher(sql);
			while (matcher.find())
			{
				final Set<String> columns = result.computeIfAbsent(matcher.group(1), k -> new TreeSet<>());
				for (final String quoted : matcher.group(2).split(","))
				{
					columns.add(quoted.trim().replace("'", ""));
				}
			}
		}

		applyColumnRenames(stripComments(new String(Files.readAllBytes(LOCK_RENAME_SQL), StandardCharsets.UTF_8)), result);
		return result;
	}

	private static void applyColumnRenames(final String sql, final Map<String, Set<String>> result)
	{
		final Matcher matcher = RENAME_COLUMN.matcher(sql);
		int renamed = 0;
		while (matcher.find())
		{
			final Set<String> columns = result.get(matcher.group(1));
			if (columns != null && columns.remove(matcher.group(2)))
			{
				columns.add(matcher.group(3));
				renamed++;
			}
		}
		assertThat(renamed).as("reset columns renamed by " + LOCK_RENAME_SQL).isEqualTo(1);
	}

	private static String stripComments(final String sql)
	{
		final Matcher matcher = LITERAL_OR_COMMENT.matcher(sql);
		final StringBuffer result = new StringBuffer();
		while (matcher.find())
		{
			matcher.appendReplacement(result, Matcher.quoteReplacement(matcher.group(1) != null ? matcher.group(1) : " "));
		}
		matcher.appendTail(result);
		return result.toString();
	}

	/** Adds the columns which an {@code INSERT INTO AD_Column ... VALUES / SELECT} row creates with CloningStrategy {@code SK}. */
	private static void addResetColumnsOfInserts(final String sql, final Map<String, Set<String>> result)
	{
		final Matcher insert = COLUMN_INSERT.matcher(sql);
		int parsedInserts = 0;
		while (insert.find())
		{
			parsedInserts++;
			final List<String> columnNames = Splitter.on(',').trimResults().splitToList(insert.group(1));
			final List<List<String>> rows = "SELECT".equalsIgnoreCase(insert.group(2))
					? ImmutableList.of(parseSelectList(sql, insert.end()))
					: parseRows(sql, insert.end());
			for (final List<String> row : rows)
			{
				assertThat(row).as("values of an AD_Column row").hasSameSizeAs(columnNames);
				final int cloningStrategyIdx = columnNames.indexOf("CloningStrategy");
				if (cloningStrategyIdx < 0 || !"'SK'".equals(row.get(cloningStrategyIdx)))
				{
					continue;
				}

				final String adTableId = row.get(columnNames.indexOf("AD_Table_ID"));
				result.computeIfAbsent(TABLE_NAMES_BY_ID.getOrDefault(adTableId, "AD_Table_ID=" + adTableId), k -> new TreeSet<>())
						.add(row.get(columnNames.indexOf("ColumnName")).replace("'", ""));
			}
		}

		// an INSERT of another shape would be skipped silently
		final Matcher insertStart = COLUMN_INSERT_START.matcher(sql);
		int inserts = 0;
		while (insertStart.find())
		{
			inserts++;
		}
		assertThat(parsedInserts).as("parsed INSERT INTO AD_Column statements").isEqualTo(inserts);
	}

	/** @return the values of the {@code (..), (..)} rows starting at the given position */
	private static List<List<String>> parseRows(final String sql, final int start)
	{
		final List<List<String>> rows = new ArrayList<>();
		List<String> row = new ArrayList<>();
		final StringBuilder value = new StringBuilder();
		boolean quoted = false;
		int depth = 0;
		for (int i = start; i < sql.length(); i++)
		{
			final char c = sql.charAt(i);
			if (c == '\'')
			{
				quoted = !quoted;
			}
			if (!quoted && c == '(' && depth++ == 0)
			{
				row = new ArrayList<>();
				value.setLength(0);
				continue;
			}
			if (!quoted && c == ')' && --depth == 0)
			{
				row.add(value.toString().trim());
				rows.add(row);
				continue;
			}
			if (!quoted && depth == 1 && c == ',')
			{
				row.add(value.toString().trim());
				value.setLength(0);
				continue;
			}
			if (depth > 0)
			{
				value.append(c);
			}
			else if (c != ',' && !Character.isWhitespace(c))
			{
				break; // end of the VALUES list
			}
		}
		return rows;
	}

	/** @return the values of the single row of an {@code INSERT ... SELECT <values> FROM ...} starting at the given position */
	private static List<String> parseSelectList(final String sql, final int start)
	{
		final List<String> row = new ArrayList<>();
		final StringBuilder value = new StringBuilder();
		boolean quoted = false;
		int depth = 0;
		for (int i = start; i < sql.length(); i++)
		{
			final char c = sql.charAt(i);
			if (c == '\'')
			{
				quoted = !quoted;
			}
			else if (!quoted && c == '(')
			{
				depth++;
			}
			else if (!quoted && c == ')')
			{
				depth--;
			}
			else if (!quoted && depth == 0 && c == ',')
			{
				row.add(value.toString().trim());
				value.setLength(0);
				continue;
			}
			else if (!quoted && depth == 0 && Character.isWhitespace(c) && sql.regionMatches(true, i + 1, "FROM", 0, 4))
			{
				row.add(value.toString().trim());
				return row;
			}
			value.append(c);
		}
		throw new IllegalStateException("No FROM after the SELECT of an INSERT INTO AD_Column: " + sql.substring(start, Math.min(sql.length(), start + 200)));
	}

	private static ImmutableSet<String> parentColumns(final String... names) {return ImmutableSet.copyOf(names);}

	private POInfo poInfo(
			final String tableName, final int adTableId, final String keyColumnName, final Set<String> parentColumnNames, final String... otherColumnNames) throws Exception
	{
		final Set<String> resetColumns = resetColumnsByTable.getOrDefault(tableName, ImmutableSet.of());
		final List<POInfoColumn> columns = new ArrayList<>();
		int seq = adTableId * 100;
		columns.add(column(seq++, tableName, keyColumnName, DisplayType.ID, true, false, ColumnCloningStrategy.Auto));
		columns.add(column(seq++, tableName, "IsActive", DisplayType.YesNo, false, false, ColumnCloningStrategy.Auto));
		for (final String parentColumnName : parentColumnNames)
		{
			columns.add(column(seq++, tableName, parentColumnName, DisplayType.TableDir, false, true, ColumnCloningStrategy.Auto));
		}
		for (final String columnName : otherColumnNames)
		{
			final ColumnCloningStrategy strategy = resetColumns.contains(columnName) ? ColumnCloningStrategy.Skip : ColumnCloningStrategy.Auto;
			columns.add(column(seq++, tableName, columnName, DisplayType.String, false, false, strategy));
		}

		final Class<?> headerClass = Class.forName(POInfo.class.getName() + "$POInfoHeader");
		final Object builder = invoke(headerClass, null, "builder");
		final Class<?> builderClass = builder.getClass();
		invoke(builderClass, builder, "tableName", String.class, tableName);
		invoke(builderClass, builder, "adTableId", AdTableId.class, AdTableId.ofRepoId(adTableId));
		invoke(builderClass, builder, "accessLevel", TableAccessLevel.class, TableAccessLevel.All);
		// the table flags as in the application dictionary: ad_table.cloningenabled / whenchildcloningstrategy / downlinecloningstrategy = 'A' (Auto)
		invoke(builderClass, builder, "cloningEnabled", TableCloningEnabled.class, TableCloningEnabled.Auto);
		invoke(builderClass, builder, "whenChildCloningStrategy", TableWhenChildCloningStrategy.class, TableWhenChildCloningStrategy.AllowCloning);
		invoke(builderClass, builder, "downlineCloningStrategy", TableDownlineCloningStrategy.class, TableDownlineCloningStrategy.Auto);
		final Object header = invoke(builderClass, builder, "build");

		final Constructor<POInfo> constructor = POInfo.class.getDeclaredConstructor(headerClass, List.class);
		constructor.setAccessible(true);
		return constructor.newInstance(header, columns);
	}

	private static void registerPOInfos(final List<POInfo> poInfos) throws ReflectiveOperationException
	{
		final Field cacheField = POInfo.class.getDeclaredField("poInfoMapCache");
		cacheField.setAccessible(true);
		@SuppressWarnings("unchecked") final CCache<Integer, POInfo.POInfoMap> cache = (CCache<Integer, POInfo.POInfoMap>)cacheField.get(null);
		cache.put(0, new POInfo.POInfoMap(poInfos));
	}

	private static Object invoke(final Class<?> clazz, final Object target, final String methodName) throws ReflectiveOperationException
	{
		final Method method = clazz.getDeclaredMethod(methodName);
		method.setAccessible(true);
		return method.invoke(target);
	}

	private static void invoke(final Class<?> clazz, final Object target, final String methodName, final Class<?> paramType, final Object value) throws ReflectiveOperationException
	{
		final Method method = clazz.getDeclaredMethod(methodName, paramType);
		method.setAccessible(true);
		method.invoke(target, value);
	}

	private static POInfoColumn column(
			final int adColumnId, final String tableName, final String columnName, final int displayType,
			final boolean isKey, final boolean isParent, final ColumnCloningStrategy cloningStrategy)
	{
		return new POInfoColumn(
				AdColumnId.ofRepoId(adColumnId),
				tableName,
				columnName,
				null, // columnSQL
				displayType,
				false, // isMandatory
				true, // isUpdateable
				null, // defaultLogic
				columnName, // columnLabel
				null, // columnDescription
				isKey,
				isParent,
				null, // AD_Reference_Value_ID
				null, // AD_Reference_Value_TableName
				-1, // AD_Reference_Value_KeyColumn_DisplayType
				null, // AD_Val_Rule_ID
				10, // fieldLength
				null, // valueMin
				null, // valueMax
				false, // isTranslated
				false, // isEncrypted
				true, // isAllowLogging
				-1, // AD_Sequence_ID
				cloningStrategy,
				false); // isIdentifier
	}
}
