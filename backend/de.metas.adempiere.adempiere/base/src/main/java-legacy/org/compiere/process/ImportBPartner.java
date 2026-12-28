package org.compiere.process;

import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_I_BPartner;

/**
 * Import {@link I_I_BPartner} records to {@link I_C_BPartner}.
 *
 * @author tsa
 */
public class ImportBPartner extends AbstractBatchImportJavaProcess<I_I_BPartner>
{

	public ImportBPartner()
	{
		super(I_I_BPartner.class);
	}
}
