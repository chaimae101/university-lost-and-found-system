import backpack from '../assets/photos/item-backpack.webp'
import headphones from '../assets/photos/item-headphones.webp'
import keys from '../assets/photos/item-keys.webp'
import walletKeys from '../assets/photos/item-wallet-keys.webp'
import jacket from '../assets/photos/item-jacket.webp'
import notebook from '../assets/photos/item-notebook.webp'
import books from '../assets/photos/item-books.webp'
import bottle from '../assets/photos/item-bottle.webp'
import camera from '../assets/photos/item-camera.webp'
import glasses from '../assets/photos/item-glasses.webp'
import laptop from '../assets/photos/item-laptop.webp'
import phone from '../assets/photos/item-phone.webp'
import umbrella from '../assets/photos/item-umbrella.webp'
import calculator from '../assets/photos/item-calculator.webp'

const categoryPhotos: Record<string, string> = {
  BAGS: backpack,
  ELECTRONICS: headphones,
  KEYS: keys,
  DOCUMENTS: walletKeys,
  CLOTHING: jacket,
  OTHER: notebook,
}

export function categoryPhoto(code: string | null | undefined): string {
  return categoryPhotos[(code ?? '').toUpperCase()] ?? notebook
}

const titlePhotos: Array<[RegExp, string]> = [
  [/calculator/i, calculator],
  [/water bottle|bottle/i, bottle],
  [/umbrella/i, umbrella],
  [/wallet|card holder|student card|bus pass/i, walletKeys],
  [/key|keys/i, keys],
  [/glasses|sunglasses|eyewear/i, glasses],
  [/headphone|earbud|earphone|airpod/i, headphones],
  [/camera/i, camera],
  [/phone|smartphone/i, phone],
  [/backpack|bag|rucksack/i, backpack],
  [/laptop|computer|usb|drive/i, laptop],
  [/jacket|hoodie|coat|clothing|scarf|shirt/i, jacket],
  [/book|textbook|notebook/i, books],
]

export function itemPhoto(item: { title: string; categoryCode?: string | null }): string {
  for (const [pattern, photo] of titlePhotos) {
    if (pattern.test(item.title)) return photo
  }
  return categoryPhoto(item.categoryCode)
}

export const photos = {
  backpack,
  headphones,
  keys,
  walletKeys,
  jacket,
  notebook,
  books,
  bottle,
  camera,
  glasses,
  laptop,
  phone,
  umbrella,
  calculator,
}
