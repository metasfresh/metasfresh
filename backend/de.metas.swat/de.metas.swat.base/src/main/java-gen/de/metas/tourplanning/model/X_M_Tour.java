// Generated Model - DO NOT CHANGE
package de.metas.tourplanning.model;

import java.sql.ResultSet;
import java.util.Properties;
import javax.annotation.Nullable;

/** Generated Model for M_Tour
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public class X_M_Tour extends org.compiere.model.PO implements I_M_Tour, org.compiere.model.I_Persistent 
{

	private static final long serialVersionUID = 778630972L;

    /** Standard Constructor */
    public X_M_Tour (final Properties ctx, final int M_Tour_ID, @Nullable final String trxName)
    {
      super (ctx, M_Tour_ID, trxName);
    }

    /** Load Constructor */
    public X_M_Tour (final Properties ctx, final ResultSet rs, @Nullable final String trxName)
    {
      super (ctx, rs, trxName);
    }


	/** Load Meta Data */
	@Override
	protected org.compiere.model.POInfo initPO(final Properties ctx)
	{
		return org.compiere.model.POInfo.getPOInfo(Table_Name);
	}

	/** 
	 * CT_TourType AD_Reference_ID=542162
	 * Reference name: CT Tour Type
	 */
	public static final int CT_TOURTYPE_AD_Reference_ID=542162;
	/** N = N */
	public static final String CT_TOURTYPE_N = "N";
	/** T = T */
	public static final String CT_TOURTYPE_T = "T";
	@Override
	public void setCT_TourType (final @Nullable java.lang.String CT_TourType)
	{
		set_Value (COLUMNNAME_CT_TourType, CT_TourType);
	}

	@Override
	public java.lang.String getCT_TourType() 
	{
		return get_ValueAsString(COLUMNNAME_CT_TourType);
	}

	@Override
	public void setM_Tour_ID (final int M_Tour_ID)
	{
		if (M_Tour_ID < 1) 
			set_ValueNoCheck (COLUMNNAME_M_Tour_ID, null);
		else 
			set_ValueNoCheck (COLUMNNAME_M_Tour_ID, M_Tour_ID);
	}

	@Override
	public int getM_Tour_ID() 
	{
		return get_ValueAsInt(COLUMNNAME_M_Tour_ID);
	}

	@Override
	public void setName (final java.lang.String Name)
	{
		set_Value (COLUMNNAME_Name, Name);
	}

	@Override
	public java.lang.String getName() 
	{
		return get_ValueAsString(COLUMNNAME_Name);
	}
}