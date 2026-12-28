package de.metas.cucumber.stepdefs.printing;

import de.metas.printing.model.I_AD_Printer_Config;
import de.metas.user.UserId;
import de.metas.util.Services;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.util.Env;

import java.util.ArrayList;
import java.util.List;

/**
 * The printer configuration of the logged-in user: without one, a direct print (report printed without preview) fails with
 * "No Printer Configuration defined" when its print job is created.
 */
public class AD_Printer_Config_StepDef
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final List<I_AD_Printer_Config> createdConfigs = new ArrayList<>();

	/**
	 * Creates an {@code AD_Printer_Config} for the logged-in user (no host key), as the printing client creates one for its user. An active one
	 * that is already there (left by an aborted earlier run: a user may have only one) is used as it is and stays.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * Given the logged-in user has an AD_Printer_Config
	 * </pre>
	 */
	@Given("the logged-in user has an AD_Printer_Config")
	public void createForLoggedInUser()
	{
		final UserId userId = Env.getLoggedUserId();
		final boolean exists = queryBL.createQueryBuilder(I_AD_Printer_Config.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_AD_Printer_Config.COLUMNNAME_AD_User_PrinterMatchingConfig_ID, userId)
				.addEqualsFilter(I_AD_Printer_Config.COLUMNNAME_ConfigHostKey, null)
				.create()
				.anyMatch();
		if (exists)
		{
			return;
		}

		final I_AD_Printer_Config config = InterfaceWrapperHelper.newInstance(I_AD_Printer_Config.class);
		config.setAD_User_PrinterMatchingConfig_ID(userId.getRepoId());
		config.setIsSharedPrinterConfig(false);
		InterfaceWrapperHelper.save(config);
		createdConfigs.add(config);
	}

	/**
	 * Guaranteed cleanup (an {@code @After} hook, not a trailing step): a no-op for every scenario that never called the step above. The config is
	 * deactivated, not deleted, as the print jobs it served may reference it; the printer config lookup only reads active configs.
	 */
	@After
	public void deactivateCreatedConfigsAfterScenario()
	{
		for (final I_AD_Printer_Config config : createdConfigs)
		{
			config.setIsActive(false);
			InterfaceWrapperHelper.save(config);
		}
		createdConfigs.clear();
	}
}
