/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2023 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

package de.metas.cucumber;

import de.metas.CommandLineParser;
import de.metas.ServerBoot;
import de.metas.acct.housekeeping.AddMissingAcctRecords;
import de.metas.cucumber.stepdefs.pos.SumUpApiStub;
import de.metas.util.Check;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_Tax;
import org.compiere.model.I_EXP_Processor;
import org.compiere.model.I_IMP_Processor;
import org.compiere.model.I_S_PostgREST_Config;
import org.compiere.util.Env;
import org.springframework.util.SocketUtils;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

import static de.metas.async.model.validator.Main.SYSCONFIG_ASYNC_INIT_DELAY_MILLIS;
import static de.metas.async.processor.impl.planner.QueueProcessorPlanner.SYSCONFIG_POLLINTERVAL_MILLIS;
import static de.metas.cucumber.InfrastructureSupport.DB_NAME;
import static de.metas.cucumber.InfrastructureSupport.DB_PASSWORD;
import static de.metas.cucumber.InfrastructureSupport.DB_USER;
import static de.metas.inoutcandidate.invalidation.IShipmentScheduleInvalidateBL.SYSCONFIG_FailOnTrxMismatch;
import static de.metas.util.web.audit.ApiAuditService.CFG_INTERNAL_PORT;
import static org.adempiere.ad.housekeeping.HouseKeepingService.SYSCONFIG_SKIP_HOUSE_KEEPING;

/**
 * Starts - via {@link InfrastructureSupport} - the database and other docker-containers.
 * Then starts {@link ServerBoot} (i.e. metasfresh {@code app}).
 * Generally invoked by {@link de.metas.cucumber.stepdefs.CucumberLifeCycleSupport_StepDef}.
 */
public class CucumberLifeCycleSupport
{
	// keep in sync when moving cucumber OR the file {@code backend/.workspace-sql-scripts.properties}
	public static final String RELATIVE_PATH_TO_METASFRESH_ROOT = "../..";

	private static boolean beforeAllMethodDone;

	/**
	 * The highest {@code C_Tax_ID} of the seed / master data taxes; set by {@link #initializeLastSeedC_Tax_ID()}.
	 */
	private static int lastSeedC_Tax_ID = -1;

	public static void beforeAll()
	{
		synchronized (CucumberLifeCycleSupport.class)
		{
			if (beforeAllMethodDone)
			{
				return; // nothing to do; we need to start metasfresh only once
			}
			final InfrastructureSupport infrastructureSupport = new InfrastructureSupport();
			infrastructureSupport.start();

			final String dbHost = infrastructureSupport.getDbHost();
			final String dbPort = Integer.toString(infrastructureSupport.getDbPort());

			final int appServerPort = SocketUtils.findAvailableTcpPort(8080);
			System.setProperty("server.port", Integer.toString(appServerPort));

			// in-process SumUp API stub; SumUpClientFactory reads the base URL from this property
			System.setProperty("sumup.baseUrl", SumUpApiStub.start());
			// the scenarios drive SumUp polling explicitly (step "metasfresh polls SumUp"); the background poller would race them
			System.setProperty("sumup.pendingTransactionsUpdater.enabled", "false");

			System.setProperty("java.awt.headless", "true"); // "simulate headless mode
			System.setProperty("app-server-run-headless", "true"); //
			System.setProperty(CFG_INTERNAL_PORT, Integer.toString(appServerPort)); //
			System.setProperty(SYSCONFIG_ASYNC_INIT_DELAY_MILLIS, "0"); // start the async processor right away; we want to get testing, and not wait
			System.setProperty(SYSCONFIG_SKIP_HOUSE_KEEPING, "true"); // skip housekeeping tasks. assume they are not needed because the DB is fresh
			System.setProperty(SYSCONFIG_POLLINTERVAL_MILLIS, "500");
			System.setProperty(SYSCONFIG_FailOnTrxMismatch, "Y"); // a flag written outside its record's transaction fails the scenario instead of only warning

			// This is a workaround;
			// Apparently, backend/metasfresh-dist/serverRoot/src/main/resources/c3p0.properties is not found in the classpass when we run this on github.
			// See https://www.mchange.com/projects/c3p0/#c3p0_properties for where in the classpath it needs to be
			System.setProperty("c3p0.maxPoolSize", "99"); // set to a value different from c3p0.properties so it's clear from where the value is taken.

			checkNativeSequencesBeforeBoot(dbHost, dbPort);

			// pass the DB settings explicitly, so ServerBoot is guaranteed to use the same DB and user as checkNativeSequencesBeforeBoot
			final String[] args = { //
					"-dbHost", dbHost,
					"-dbPort", dbPort,
					"-dbName", DB_NAME,
					"-dbUser", DB_USER,
					"-dbPassword", DB_PASSWORD,
					"-rabbitHost", infrastructureSupport.getRabbitHost(),
					"-rabbitPort", Integer.toString(infrastructureSupport.getRabbitPort()),
					"-rabbitUser", infrastructureSupport.getRabbitUser(),
					"-rabbitPassword", infrastructureSupport.getRabbitPassword()
			};
			ServerBoot.main(args);

			Env.setClientId(Env.getCtx(), ClientId.METASFRESH);

			update_ReplicationProcessors();
			upsert_PostgRESTConfig(infrastructureSupport);

			SpringContextHolder.instance.getBean(AddMissingAcctRecords.class).executeTask();

			initializeLastSeedC_Tax_ID();

			beforeAllMethodDone = true;
		}
	}

	/**
	 * Remembers where the seed / master data taxes end (the highest {@code C_Tax_ID} before the first scenario runs),
	 * so that steps can check the taxes the database ships with without being affected by the taxes that features create in the shared database.
	 * <p>
	 * An ID cut-off is used because {@code Created} cannot tell the two apart: scenarios mock the clock that {@code Created} is taken from.
	 */
	private static void initializeLastSeedC_Tax_ID()
	{
		lastSeedC_Tax_ID = Services.get(IQueryBL.class).createQueryBuilder(I_C_Tax.class)
				.create()
				.maxInt(I_C_Tax.COLUMNNAME_C_Tax_ID);
	}

	/**
	 * @return the highest {@code C_Tax_ID} of the seed / master data taxes; see {@link #initializeLastSeedC_Tax_ID()}
	 */
	public static int getLastSeedC_Tax_ID()
	{
		Check.assume(beforeAllMethodDone, "infrastructure and metasfresh are running");
		return lastSeedC_Tax_ID;
	}

	/**
	 * Same as {@code de.metas.server.housekeep.SequenceCheckHouseKeepingTask}, but run while nothing else writes to the database.
	 * <p>
	 * {@code dba_seq_check_native()} resets each native sequence to {@code max(ID) + 1}. It cannot see rows that another transaction has inserted
	 * but not yet committed, so it can move a sequence back below an ID that was already handed out; the next insert then fails with a duplicate key.
	 * Once {@link ServerBoot} runs, the async workpackage processors (started without delay, see {@code SYSCONFIG_ASYNC_INIT_DELAY_MILLIS} above)
	 * already insert rows, so the check must run before the server is started.
	 */
	private static void checkNativeSequencesBeforeBoot(@NonNull final String dbHost, @NonNull final String dbPort)
	{
		final String dbUrl = "jdbc:postgresql://" + dbHost + ":" + dbPort + "/" + DB_NAME;
		try (final Connection connection = DriverManager.getConnection(dbUrl, DB_USER, DB_PASSWORD);
				final Statement statement = connection.createStatement())
		{
			statement.execute("SELECT dba_seq_check_native()");
		}
		catch (final SQLException e)
		{
			throw new AdempiereException("Failed to check the native sequences of " + dbUrl, e);
		}
	}

	/**
	 * Make sure to avoid irrelevant but still distracting errors like
	 * <pre>
	 * Cause: java.net.UnknownHostException: No such host is known (rabbitmq)"
	 * [...]
	 * </pre>
	 */
	private static void update_ReplicationProcessors()
	{
		final ServerBoot serverBoot = SpringContextHolder.instance.getBean(ServerBoot.class);
		final CommandLineParser.CommandLineOptions commandLineOptions = serverBoot.getCommandLineOptions();

		final String rabbitPassword = commandLineOptions.getRabbitPassword();
		final String rabbitUser = commandLineOptions.getRabbitUser();
		final Integer rabbitPort = commandLineOptions.getRabbitPort();
		final String rabbitHost = commandLineOptions.getRabbitHost();

		final IQueryBL queryBL = Services.get(IQueryBL.class);
		queryBL.createQueryBuilder(I_IMP_Processor.class).addOnlyActiveRecordsFilter()
				.addNotEqualsFilter(I_IMP_Processor.COLUMNNAME_Host, rabbitHost)
				.create()
				.updateDirectly().addSetColumnValue(I_IMP_Processor.COLUMNNAME_Host, rabbitHost)
				.execute();
		queryBL.createQueryBuilder(I_IMP_Processor.class).addOnlyActiveRecordsFilter()
				.addNotEqualsFilter(I_IMP_Processor.COLUMNNAME_Port, rabbitPort)
				.create()
				.updateDirectly().addSetColumnValue(I_IMP_Processor.COLUMNNAME_Port, rabbitPort)
				.execute();
		queryBL.createQueryBuilder(I_IMP_Processor.class).addOnlyActiveRecordsFilter()
				.addNotEqualsFilter(I_IMP_Processor.COLUMNNAME_Account, rabbitUser)
				.create()
				.updateDirectly().addSetColumnValue(I_IMP_Processor.COLUMNNAME_Account, rabbitUser)
				.execute();
		queryBL.createQueryBuilder(I_IMP_Processor.class).addOnlyActiveRecordsFilter()
				.addNotEqualsFilter(I_IMP_Processor.COLUMNNAME_PasswordInfo, rabbitPassword)
				.create()
				.updateDirectly().addSetColumnValue(I_IMP_Processor.COLUMNNAME_PasswordInfo, rabbitPassword)
				.execute();

		queryBL.createQueryBuilder(I_EXP_Processor.class).addOnlyActiveRecordsFilter()
				.addNotEqualsFilter(I_EXP_Processor.COLUMNNAME_Host, rabbitHost)
				.create()
				.updateDirectly().addSetColumnValue(I_EXP_Processor.COLUMNNAME_Host, rabbitHost)
				.execute();
		queryBL.createQueryBuilder(I_EXP_Processor.class).addOnlyActiveRecordsFilter()
				.addNotEqualsFilter(I_EXP_Processor.COLUMNNAME_Port, rabbitPort)
				.create()
				.updateDirectly().addSetColumnValue(I_EXP_Processor.COLUMNNAME_Port, rabbitPort)
				.execute();
		queryBL.createQueryBuilder(I_EXP_Processor.class).addOnlyActiveRecordsFilter()
				.addNotEqualsFilter(I_EXP_Processor.COLUMNNAME_Account, rabbitUser)
				.create()
				.updateDirectly().addSetColumnValue(I_EXP_Processor.COLUMNNAME_Account, rabbitUser)
				.execute();
		queryBL.createQueryBuilder(I_EXP_Processor.class).addOnlyActiveRecordsFilter()
				.addNotEqualsFilter(I_EXP_Processor.COLUMNNAME_PasswordInfo, rabbitPassword)
				.create()
				.updateDirectly().addSetColumnValue(I_EXP_Processor.COLUMNNAME_PasswordInfo, rabbitPassword)
				.execute();
	}

	/**
	 * Upsert S_PostgREST_Config such that it points to the currently running postgrest-instance
	 */
	private static void upsert_PostgRESTConfig(@NonNull final InfrastructureSupport infrastructureSupport)
	{
		final String baseURL = "http://" + infrastructureSupport.getPostgRESTHost() + ":" + infrastructureSupport.getPostgRESTPort();

		final IQueryBL queryBL = Services.get(IQueryBL.class);

		final int updatedRecords = queryBL.createQueryBuilder(I_S_PostgREST_Config.class)
				.create()
				.updateDirectly()
				.addSetColumnValue(I_S_PostgREST_Config.COLUMNNAME_Base_url, baseURL)
				.execute();

		if (updatedRecords > 0)
		{
			return;
		}

		final I_S_PostgREST_Config newConfig = InterfaceWrapperHelper.newInstance(I_S_PostgREST_Config.class);
		newConfig.setBase_url(baseURL);
		InterfaceWrapperHelper.saveRecord(newConfig);
	}

	public void afterAll()
	{
		// nothing to do, currently
	}
}
