import backpack from '../assets/photos/item-backpack.webp'
import headphones from '../assets/photos/item-headphones.webp'
import earbuds from '../assets/photos/item-earbuds.webp'
import keys from '../assets/photos/item-keys.webp'
import wallet from '../assets/photos/item-wallet.webp'
import cardHolder from '../assets/photos/item-card-holder.webp'
import jacket from '../assets/photos/item-jacket.webp'
import hoodie from '../assets/photos/item-hoodie.webp'
import notebook from '../assets/photos/item-notebook.webp'
import books from '../assets/photos/item-books.webp'
import textbook from '../assets/photos/item-textbook.webp'
import bottle from '../assets/photos/item-bottle.webp'
import camera from '../assets/photos/item-camera.webp'
import glasses from '../assets/photos/item-glasses.webp'
import laptop from '../assets/photos/item-laptop.webp'
import phone from '../assets/photos/item-phone.webp'
import umbrella from '../assets/photos/item-umbrella.webp'
import calculator from '../assets/photos/item-calculator.webp'
import usb from '../assets/photos/item-usb.webp'

const categoryPhotos: Record<string, string> = {
  BAGS: backpack,
  ELECTRONICS: headphones,
  KEYS: keys,
  DOCUMENTS: cardHolder,
  CLOTHING: jacket,
  OTHER: notebook,
}

export function categoryPhoto(code: string | null | undefined): string {
  return categoryPhotos[(code ?? '').toUpperCase()] ?? notebook
}

const photosByKey: Record<string, string> = {
  backpack,
  headphones,
  earbuds,
  keys,
  wallet,
  cardHolder,
  jacket,
  hoodie,
  notebook,
  books,
  textbook,
  bottle,
  camera,
  glasses,
  laptop,
  phone,
  umbrella,
  calculator,
  usb,
}

/** Resolve a backend default-image key. Returns null for unknown keys. */
export function photoForKey(key: string | null | undefined): string | null {
  if (!key) return null
  return photosByKey[key] ?? null
}

const titlePhotos: Array<[RegExp, string]> = [
  [/calculator/i, calculator],
  [/water bottle|bottle/i, bottle],
  [/umbrella/i, umbrella],
  [/earbud|airpod|earphone/i, earbuds],
  [/headphone/i, headphones],
  [/usb|flash drive|memory stick|pendrive/i, usb],
  [/calculus|textbook/i, textbook],
  [/notebook/i, notebook],
  [/book|novel|manual/i, books],
  [/wallet|purse/i, wallet],
  [/card holder|student card|id card|bus pass|campus card/i, cardHolder],
  [/hoodie|sweatshirt/i, hoodie],
  [/jacket|denim|coat|clothing|scarf|shirt/i, jacket],
  [/key|keys|keychain/i, keys],
  [/glasses|sunglasses|eyewear|spectacles/i, glasses],
  [/camera/i, camera],
  [/phone|smartphone/i, phone],
  [/backpack|bag|rucksack/i, backpack],
  [/laptop|computer/i, laptop],
]

/**
 * Fallback illustration used only when a report has no uploaded photo.
 * When the backend supplies defaultImageKey, that key wins. The title/category
 * matching mirrors the backend catalog for older saved responses.
 */
export function itemPhoto(item: {
  title: string
  categoryCode?: string | null
  defaultImageKey?: string | null
}): string {
  const keyed = photoForKey(item.defaultImageKey)
  if (keyed) return keyed
  for (const [pattern, photo] of titlePhotos) {
    if (pattern.test(item.title)) return photo
  }
  return categoryPhoto(item.categoryCode)
}

export const photos = {
  backpack,
  headphones,
  earbuds,
  keys,
  wallet,
  cardHolder,
  jacket,
  hoodie,
  notebook,
  books,
  textbook,
  bottle,
  camera,
  glasses,
  laptop,
  phone,
  umbrella,
  calculator,
  usb,
}
