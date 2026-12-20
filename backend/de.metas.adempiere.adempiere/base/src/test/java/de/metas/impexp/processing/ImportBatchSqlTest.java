package de.metas.impexp.processing;

import com.google.common.collect.ImmutableSet;
import de.metas.process.PInstanceId;
import org.adempiere.ad.dao.impl.SqlQueryOrderBy;
import org.adempiere.service.ClientId;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ImportBatchSqlTest
{
	private static ImportRecordsSelection selection()
	{
		return ImportRecordsSelection.builder()
				.importTableName("I_Product")
				.importKeyColumnName("I_Product_ID")
				.clientId(ClientId.ofRepoId(1000000))
				.selectionId(PInstanceId.ofRepoId(77))
				.build();
	}

	private static String normalized(final String sql)
	{
		return sql.replaceAll("\\s+", " ").trim();
	}

	@Test
	void selection_onlyActiveRows_addsActiveFilterAfterClientFilter()
	{
		final String sql = normalized(selection().withOnlyActiveRows(true).toSqlWhereClause("I_Product"));
		assertThat(sql).contains("I_Product.AD_Client_ID=1000000 AND COALESCE(I_Product.IsActive,'Y')='Y'");
		assertThat(sql.indexOf("IsActive")).isLessThan(sql.indexOf("T_SELECTION"));
	}

	@Test
	void selection_default_hasNoActiveFilter()
	{
		assertThat(selection().toSqlWhereClause("I_Product")).doesNotContain("IsActive");
	}

	@Test
	void selection_empty_isAWellFormedAndClause()
	{
		assertThat(normalized(selection().withEmpty(true).toSqlWhereClause("I_Product"))).isEqualTo("AND 1=2");
	}

	@Test
	void keyWalk_withoutCursor_ordersByKeyAndLimitsBeforeExtension()
	{
		final String sql = normalized(ImportBatchSql.toKeyWalkSql("I_Product", "I_Product_ID", "Value", selection(), false));
		assertThat(sql).startsWith("WITH head AS (SELECT I_Product_ID AS id, AD_Org_ID AS org, COALESCE(Value,'') AS grp FROM I_Product");
		assertThat(sql).contains("COALESCE(I_IsImported,'N')='N' AND COALESCE(IsActive,'Y')='Y'");
		assertThat(sql).contains("ORDER BY AD_Org_ID, COALESCE(Value,''), I_Product_ID LIMIT ?)");
		assertThat(sql).doesNotContain("> (?, ?, ?)");
		assertThat(sql).contains("last AS (SELECT org, grp, id FROM head ORDER BY org DESC, grp DESC, id DESC LIMIT 1)");
		assertThat(sql).contains("UNION ALL SELECT t.I_Product_ID, t.AD_Org_ID, COALESCE(t.Value,'') FROM I_Product t JOIN last ON t.AD_Org_ID=last.org AND COALESCE(t.Value,'')=last.grp AND t.I_Product_ID > last.id");
		assertThat(sql).endsWith("ORDER BY 2, 3, 1");
	}

	@Test
	void keyWalk_withCursor_usesTupleComparisonMatchingTheIndexExpression()
	{
		final String sql = normalized(ImportBatchSql.toKeyWalkSql("I_Product", "I_Product_ID", "Value", selection(), true));
		assertThat(sql).contains("AND (AD_Org_ID, COALESCE(Value,''), I_Product_ID) > (?, ?, ?) ORDER BY AD_Org_ID, COALESCE(Value,''), I_Product_ID LIMIT ?)");
	}

	@Test
	void keyWalk_extensionPartUsesTableAliasInSelectionFilter()
	{
		final String sql = normalized(ImportBatchSql.toKeyWalkSql("I_Product", "I_Product_ID", "Value", selection(), false));
		assertThat(sql).contains("t.AD_Client_ID=1000000");
		assertThat(sql).contains("zz.T_Selection_ID=t.I_Product_ID");
	}

	@Test
	void notImportedSelection_takesOpenAndFlaggedRowsOfTheMainSelection_withoutOrderOrLimit()
	{
		final ImportRecordsSelection clientWideActiveRows = ImportRecordsSelection.builder()
				.importTableName("I_Product")
				.importKeyColumnName("I_Product_ID")
				.clientId(ClientId.ofRepoId(1000000))
				.build()
				.withOnlyActiveRows(true);

		final String sql = normalized(ImportBatchSql.toNotImportedSelectionSql("I_Product", "I_Product_ID", clientWideActiveRows));

		assertThat(sql).isEqualTo("INSERT INTO T_Selection (AD_PInstance_ID, T_Selection_ID) SELECT ?, I_Product_ID FROM I_Product"
				+ " WHERE COALESCE(I_IsImported,'N')<>'Y' AND (I_Product.AD_Client_ID=1000000 AND COALESCE(I_Product.IsActive,'Y')='Y')");
	}

	@Test
	void notImportedSelection_ofAMainSelectionWithItsOwnSelection_staysInsideIt()
	{
		final String sql = normalized(ImportBatchSql.toNotImportedSelectionSql("I_Product", "I_Product_ID", selection().withOnlyActiveRows(true)));

		assertThat(sql).contains("COALESCE(I_IsImported,'N')<>'Y' AND (I_Product.AD_Client_ID=1000000 AND COALESCE(I_Product.IsActive,'Y')='Y' AND ");
		assertThat(sql).contains("zz.T_Selection_ID=I_Product.I_Product_ID");
		assertThat(sql).contains("zz.AD_PInstance_ID=77");
	}

	@Test
	void limitedSelection_ordersByImportOrderThenKey_withRealOrderByAndLimit()
	{
		final String sql = normalized(ImportBatchSql.toLimitedSelectionSql(
				"I_BPartner", "I_BPartner_ID", selection(), ImmutableSet.of(), SqlQueryOrderBy.of("AD_Org_ID, BPValue")));
		assertThat(sql).startsWith("INSERT INTO T_Selection (AD_PInstance_ID, T_Selection_ID) SELECT ?, I_BPartner_ID FROM I_BPartner WHERE");
		assertThat(sql).contains("COALESCE(I_IsImported,'N')='N' AND COALESCE(IsActive,'Y')='Y'");
		assertThat(sql).doesNotContain("<>'Y'");
		assertThat(sql).endsWith("ORDER BY AD_Org_ID, BPValue, I_BPartner_ID LIMIT ?");
		assertThat(sql).doesNotContain("NOT IN");
	}

	@Test
	void limitedSelection_excludedIds_areNotInFilter()
	{
		final String sql = normalized(ImportBatchSql.toLimitedSelectionSql(
				"I_BPartner", "I_BPartner_ID", selection(), ImmutableSet.of(5, 9), SqlQueryOrderBy.of("I_BPartner_ID")));
		assertThat(sql).contains("AND NOT (I_BPartner_ID IN (5,9))");
		assertThat(sql).endsWith("ORDER BY I_BPartner_ID, I_BPartner_ID LIMIT ?");
	}
}
