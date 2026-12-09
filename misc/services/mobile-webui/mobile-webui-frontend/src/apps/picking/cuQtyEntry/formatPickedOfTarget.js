import { formatQtyToHumanReadable, formatQtyToHumanReadableStr } from '../../../utils/qtys';

/**
 * "picked / to pick" as shown to the picker, e.g. `4 / 8 Stk`.
 * Both quantities in the same display unit: the unit is shown once (`4 / 8 Stk`); in different units (kg vs g) each keeps its own (`500 g / 2 kg`).
 *
 * @param qtyPicked quantity picked (or rejected) so far on the line
 * @param qtyToPick quantity to pick on the line
 * @param uom unit of both quantities
 * @return the text, never empty
 */
export const formatPickedOfTarget = ({ qtyPicked, qtyToPick, uom }) => {
  const picked = formatQtyToHumanReadable({ qty: qtyPicked, uom });
  const target = formatQtyToHumanReadable({ qty: qtyToPick, uom });

  if (picked.uomEffective === target.uomEffective) {
    return `${picked.qtyEffectiveStr} / ${target.qtyEffectiveStr}${
      target.uomEffective ? ' ' + target.uomEffective : ''
    }`;
  }
  return `${formatQtyToHumanReadableStr({ qty: qtyPicked, uom })} / ${formatQtyToHumanReadableStr({
    qty: qtyToPick,
    uom,
  })}`;
};
