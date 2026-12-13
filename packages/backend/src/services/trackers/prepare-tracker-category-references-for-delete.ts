import TrackerCategories from '@models/tracker-categories.model';
import TrackerLineCategories from '@models/tracker-line-categories.model';
import TrackerLines from '@models/tracker-lines.model';
import { Op } from 'sequelize';

/** Rows of trackers that already track the replacement are left to cascade away with the category. */
const repointTrackerCategoriesOnCategoryDelete = async ({
  categoryId,
  replacementCategoryId,
}: {
  categoryId: string;
  replacementCategoryId: string;
}): Promise<void> => {
  const holders = await TrackerCategories.findAll({
    where: { categoryId: replacementCategoryId },
    attributes: ['trackerId'],
  });
  await TrackerCategories.update(
    { categoryId: replacementCategoryId },
    { where: { categoryId, trackerId: { [Op.notIn]: holders.map((row) => row.trackerId) } } },
  );
};

/** Without a replacement, a tracker line left with no categories is deleted. */
const mergeTrackerLinesOnCategoryDelete = async ({
  categoryId,
  replacementCategoryId,
}: {
  categoryId: string;
  replacementCategoryId: string | null;
}): Promise<void> => {
  const rows = await TrackerLineCategories.findAll({ where: { categoryId }, attributes: ['lineId'] });
  const lineIds = rows.map((row) => row.lineId);
  if (!lineIds.length) return;

  if (replacementCategoryId) {
    const holders = await TrackerLineCategories.findAll({
      where: { lineId: { [Op.in]: lineIds }, categoryId: replacementCategoryId },
      attributes: ['lineId'],
    });
    const holderIds = new Set(holders.map((row) => row.lineId));
    const repointIds = lineIds.filter((lineId) => !holderIds.has(lineId));
    if (repointIds.length) {
      await TrackerLineCategories.update(
        { categoryId: replacementCategoryId },
        { where: { categoryId, lineId: { [Op.in]: repointIds } } },
      );
    }
    return;
  }

  const survivors = await TrackerLineCategories.findAll({
    where: { lineId: { [Op.in]: lineIds }, categoryId: { [Op.ne]: categoryId } },
    attributes: ['lineId'],
  });
  const survivorIds = new Set(survivors.map((row) => row.lineId));
  const emptiedIds = lineIds.filter((lineId) => !survivorIds.has(lineId));
  if (emptiedIds.length) await TrackerLines.destroy({ where: { id: { [Op.in]: emptiedIds } } });
};

/**
 * Preserve surviving tracker line and rule memberships before deleting a category.
 * The caller owns authorization, the surrounding transaction and the eventual delete/cascade.
 */
export const prepareTrackerCategoryReferencesForDelete = async ({
  categoryId,
  replacementCategoryId,
}: {
  categoryId: string;
  replacementCategoryId: string | null;
}): Promise<void> => {
  await mergeTrackerLinesOnCategoryDelete({ categoryId, replacementCategoryId });
  if (replacementCategoryId !== null) {
    await repointTrackerCategoriesOnCategoryDelete({ categoryId, replacementCategoryId });
  }
};
