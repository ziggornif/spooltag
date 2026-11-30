package io.github.ziggornif.spooltag.ui

import android.content.res.Resources
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.data.GENERIC_BRAND_SLUG
import io.github.ziggornif.spooltag.data.GENERIC_MATERIAL_PREFIX
import io.github.ziggornif.spooltag.draft.TagDraft

internal fun Resources.genericBrandLabel(slug: String?): String? =
    if (slug == GENERIC_BRAND_SLUG) getString(R.string.library_generic_brand) else null

internal fun Resources.genericMaterialLabel(slug: String?): String? =
    slug?.takeIf { it.startsWith(GENERIC_MATERIAL_PREFIX) }?.let {
        getString(R.string.library_generic_material, it.removePrefix(GENERIC_MATERIAL_PREFIX).uppercase())
    }

internal fun Resources.draftTemplateLabel(draft: TagDraft, field: String): String? {
    if (draft.current.values[field] != draft.baseline.values[field]) return null
    return baselineTemplateLabel(draft, field)
}

internal fun Resources.baselineTemplateLabel(draft: TagDraft, field: String): String? =
    when (field) {
        "material_name" -> genericMaterialLabel(draft.sourceMaterialSlug)
        "brand_name" -> genericBrandLabel(draft.sourceBrandSlug)
        else -> null
    }
