// The soil, watering and water source of a plot (ATC-014). Each one is optional: a farmer who
// does not know leaves it empty, and the plot is saved without it.
import type { components } from '../../../api/generated/schema'
import type { PlotFormValues } from '../schemas/farmSchemas'

export type PlotConditions = components['schemas']['PlotConditions']
type Choice<K extends keyof PlotConditions> = NonNullable<PlotConditions[K]>

/** The choices, in the order the form shows them. The same lists as the server. */
export const SOIL_TYPES = [
  'SANDY',
  'LOAMY',
  'CLAY',
  'RED_EARTH',
  'ALLUVIAL',
  'PEATY',
  'OTHER',
] as const satisfies readonly Choice<'soilType'>[]

export const IRRIGATION = [
  'RAIN_FED',
  'FLOOD',
  'SPRINKLER',
  'DRIP',
  'BY_HAND',
  'OTHER',
] as const satisfies readonly Choice<'irrigation'>[]

export const WATER_SOURCES = [
  'RAIN',
  'TANK',
  'CANAL',
  'RIVER',
  'WELL',
  'TUBE_WELL',
  'PIPE',
  'OTHER',
] as const satisfies readonly Choice<'waterSource'>[]

/** Picks the value out of a list, so a value the form does not know is never sent */
function choice<T extends string>(list: readonly T[], value: string): T | undefined {
  return list.find((item) => item === value)
}

/**
 * What the form sends. Left out when nothing is chosen; the server then saves the plot without
 * them, which is also how a farmer clears them when changing a plot.
 */
export function conditionsFrom(
  values: Pick<PlotFormValues, 'soilType' | 'irrigation' | 'waterSource'>,
): PlotConditions | undefined {
  const conditions = {
    soilType: choice(SOIL_TYPES, values.soilType),
    irrigation: choice(IRRIGATION, values.irrigation),
    waterSource: choice(WATER_SOURCES, values.waterSource),
  }
  return Object.values(conditions).some(Boolean) ? conditions : undefined
}
