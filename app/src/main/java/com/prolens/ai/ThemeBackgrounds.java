package com.prolens.ai;

/** Maps each original Smart Template ID to its own offline, empty environment plate. */
final class ThemeBackgrounds {
 private ThemeBackgrounds() {}
 private static final String[][] THEME_IDS={
  {"royal-reveal","runway-editorial","pearl-beauty","city-rush","horizon-stories","signature-product","cafe-moments","property-reveal","creator-pulse","minimal-story"},
  {"velvet-gala","paris-chic","rose-quartz","urban-denim","coastal-escape","clean-tech","garden-brunch","glass-penthouse","pop-studio","morning-linen"},
  {"midnight-luxe","monochrome-muse","golden-glow","retro-weekend","alpine-retreat","artisan-story","noir-dining","marble-residence","neon-night","rainy-day"},
  {"emerald-palace","desert-couture","botanical-spa","sport-luxe","tropical-retreat","studio-unbox","tea-lounge","urban-loft","cherry-pop","bookish-hours"},
  {"starlight-affair","tokyo-tailored","ice-crystal","sandstone-street","city-postcard","black-label","sunset-terrace","garden-villa","electric-sport","quiet-evening"},
  {"bg-maldives-beach","bg-alpine-lake","bg-lavender-fields","bg-bamboo-forest","bg-waterfall-garden","bg-autumn-park","bg-cherry-blossom","bg-snow-forest","bg-savanna-sunset","bg-mediterranean-garden"},
  {"bg-dubai-skyline","bg-marina-walk","bg-old-dubai","bg-paris-boulevard","bg-new-york-rooftop","bg-london-streets","bg-tokyo-night","bg-santorini-steps","bg-istanbul-terrace","bg-venice-canal"},
  {"bg-gold-lobby","bg-royal-palace","bg-modern-mansion","bg-marble-staircase","bg-champagne-lounge","bg-penthouse-night","bg-crystal-ballroom","bg-classic-salon","bg-luxury-boutique","bg-executive-office"},
  {"bg-white-cyclorama","bg-black-studio","bg-soft-pink-studio","bg-blue-studio","bg-neutral-editorial","bg-podcast-studio","bg-creator-desk","bg-office-daylight","bg-makeup-studio","bg-fashion-runway"},
  {"bg-wedding-garden","bg-celebration-hall","bg-red-carpet","bg-concert-stage","bg-rooftop-party","bg-beach-cabana","bg-pool-terrace","bg-gym-strength","bg-yoga-sanctuary","bg-race-track"},
  {"bg-pastel-dream","bg-cyber-neon","bg-gold-geometry","bg-coral-pop","bg-ice-palace","bg-vintage-cinema","bg-boho-retreat","bg-arabian-majlis","bg-space-observatory","bg-art-gallery"}
 };
 static final class Tile {
  final String asset; final int column,row;
  Tile(String asset,int column,int row){this.asset=asset;this.column=column;this.row=row;}
 }
 static Tile locate(String themeId){
  for(int group=0;group<THEME_IDS.length;group++){
   for(int cell=0;cell<THEME_IDS[group].length;cell++){
    if(THEME_IDS[group][cell].equals(themeId)){
     String asset=group==0?"local_template_backgrounds.jpg":"local_template_backgrounds_"+group+".jpg";
     return new Tile(asset,cell%5,cell/5);
    }
   }
  }
  throw new IllegalArgumentException("Offline background unavailable for this theme");
 }
}
