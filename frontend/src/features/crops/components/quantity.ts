/** 1250.5 -> "1,250.5", the same in every language */
export const formatQuantity = (value: number) =>
  value.toLocaleString('en-LK', { maximumFractionDigits: 3 })
