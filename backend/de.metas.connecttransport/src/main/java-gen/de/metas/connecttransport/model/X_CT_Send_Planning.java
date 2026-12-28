// Generated Model - DO NOT CHANGE
package de.metas.connecttransport.model;

import java.sql.ResultSet;
import java.util.Properties;
import javax.annotation.Nullable;

/** Generated Model for CT_Send_Planning
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public class X_CT_Send_Planning extends org.compiere.model.PO implements I_CT_Send_Planning, org.compiere.model.I_Persistent 
{

	private static final long serialVersionUID = -1763037228L;

    /** Standard Constructor */
    public X_CT_Send_Planning (final Properties ctx, final int CT_Send_Planning_ID, @Nullable final String trxName)
    {
      super (ctx, CT_Send_Planning_ID, trxName);
    }

    /** Load Constructor */
    public X_CT_Send_Planning (final Properties ctx, final ResultSet rs, @Nullable final String trxName)
    {
      super (ctx, rs, trxName);
    }


	/** Load Meta Data */
	@Override
	protected org.compiere.model.POInfo initPO(final Properties ctx)
	{
		return org.compiere.model.POInfo.getPOInfo(Table_Name);
	}

	@Override
	public void setCT_Send_ID (final int CT_Send_ID)
	{
		if (CT_Send_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_CT_Send_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_CT_Send_ID, CT_Send_ID);
	}

	@Override
	public int getCT_Send_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_CT_Send_ID);
	}

	@Override
	public void setCT_Send_Planning_ID (final int CT_Send_Planning_ID)
	{
		if (CT_Send_Planning_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_CT_Send_Planning_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_CT_Send_Planning_ID, CT_Send_Planning_ID);
	}

	@Override
	public int getCT_Send_Planning_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_CT_Send_Planning_ID);
	}

	@Override
	public void setCT_StopKey (final @Nullable java.lang.String CT_StopKey)
	{
		set_ValueNoCheck (COLUMNNAME_CT_StopKey, CT_StopKey);
	}

	@Override
	public java.lang.String getCT_StopKey() 
	{
		return get_ValueAsString(COLUMNNAME_CT_StopKey);
	}

	@Override
	public void setM_Delivery_Planning_ID (final int M_Delivery_Planning_ID)
	{
		if (M_Delivery_Planning_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_M_Delivery_Planning_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_M_Delivery_Planning_ID, M_Delivery_Planning_ID);
	}

	@Override
	public int getM_Delivery_Planning_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_M_Delivery_Planning_ID);
	}

	@Override
	public void setM_ReturnPickup_ID (final int M_ReturnPickup_ID)
	{
		if (M_ReturnPickup_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_M_ReturnPickup_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_M_ReturnPickup_ID, M_ReturnPickup_ID);
	}

	@Override
	public int getM_ReturnPickup_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_M_ReturnPickup_ID);
	}
}