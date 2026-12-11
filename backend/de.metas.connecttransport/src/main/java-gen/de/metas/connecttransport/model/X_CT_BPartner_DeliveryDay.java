// Generated Model - DO NOT CHANGE
package de.metas.connecttransport.model;

import java.sql.ResultSet;
import java.util.Properties;
import javax.annotation.Nullable;

/** Generated Model for CT_BPartner_DeliveryDay
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public class X_CT_BPartner_DeliveryDay extends org.compiere.model.PO implements I_CT_BPartner_DeliveryDay, org.compiere.model.I_Persistent 
{

	private static final long serialVersionUID = 1182239995L;

    /** Standard Constructor */
    public X_CT_BPartner_DeliveryDay (final Properties ctx, final int CT_BPartner_DeliveryDay_ID, @Nullable final String trxName)
    {
      super (ctx, CT_BPartner_DeliveryDay_ID, trxName);
    }

    /** Load Constructor */
    public X_CT_BPartner_DeliveryDay (final Properties ctx, final ResultSet rs, @Nullable final String trxName)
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
	public void setC_BPartner_ID (final int C_BPartner_ID)
	{
		if (C_BPartner_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_C_BPartner_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_C_BPartner_ID, C_BPartner_ID);
	}

	@Override
	public int getC_BPartner_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_C_BPartner_ID);
	}

	@Override
	public void setCT_BPartner_DeliveryDay_ID (final int CT_BPartner_DeliveryDay_ID)
	{
		if (CT_BPartner_DeliveryDay_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_CT_BPartner_DeliveryDay_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_CT_BPartner_DeliveryDay_ID, CT_BPartner_DeliveryDay_ID);
	}

	@Override
	public int getCT_BPartner_DeliveryDay_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_CT_BPartner_DeliveryDay_ID);
	}

	/** 
	 * WeekDay AD_Reference_ID=167
	 * Reference name: Weekdays
	 */
	public static final int WEEKDAY_AD_Reference_ID=167;
	/** Sunday = 7 */
	public static final String WEEKDAY_Sunday = "7";
	/** Monday = 1 */
	public static final String WEEKDAY_Monday = "1";
	/** Tuesday = 2 */
	public static final String WEEKDAY_Tuesday = "2";
	/** Wednesday = 3 */
	public static final String WEEKDAY_Wednesday = "3";
	/** Thursday = 4 */
	public static final String WEEKDAY_Thursday = "4";
	/** Friday = 5 */
	public static final String WEEKDAY_Friday = "5";
	/** Saturday = 6 */
	public static final String WEEKDAY_Saturday = "6";
	@Override
	public void setWeekDay (final java.lang.String WeekDay)
	{
		set_Value (COLUMNNAME_WeekDay, WeekDay);
	}

	@Override
	public java.lang.String getWeekDay() 
	{
		return get_ValueAsString(COLUMNNAME_WeekDay);
	}
}