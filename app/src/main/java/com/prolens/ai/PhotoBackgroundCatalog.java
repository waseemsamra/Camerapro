package com.prolens.ai;
import java.util.*;
import androidx.media3.common.util.UnstableApi;
@UnstableApi
final class PhotoBackgroundCatalog {
 static final class Entry {
  final String id,name,category; final int index;
  Entry(String id,String name,String category,int index){this.id=id;this.name=name;this.category=category;this.index=index;}
 }
 static final Entry[] ALL;
 static {
  ArrayList<Entry> entries=new ArrayList<>();
  for(SmartTemplates.Theme t:SmartTemplates.CATALOG)entries.add(new Entry(t.id,t.name,t.category,entries.size()));
  entries.add(new Entry("bg-maldives-beach","Maldives Beach","Nature",entries.size()));
  entries.add(new Entry("bg-alpine-lake","Alpine Lake","Nature",entries.size()));
  entries.add(new Entry("bg-lavender-fields","Lavender Fields","Nature",entries.size()));
  entries.add(new Entry("bg-bamboo-forest","Bamboo Forest","Nature",entries.size()));
  entries.add(new Entry("bg-waterfall-garden","Waterfall Garden","Nature",entries.size()));
  entries.add(new Entry("bg-autumn-park","Autumn Park","Nature",entries.size()));
  entries.add(new Entry("bg-cherry-blossom","Cherry Blossom","Nature",entries.size()));
  entries.add(new Entry("bg-snow-forest","Snow Forest","Nature",entries.size()));
  entries.add(new Entry("bg-savanna-sunset","Savanna Sunset","Nature",entries.size()));
  entries.add(new Entry("bg-mediterranean-garden","Mediterranean Garden","Nature",entries.size()));
  entries.add(new Entry("bg-dubai-skyline","Dubai Skyline","City & travel",entries.size()));
  entries.add(new Entry("bg-marina-walk","Marina Walk","City & travel",entries.size()));
  entries.add(new Entry("bg-old-dubai","Old Dubai","City & travel",entries.size()));
  entries.add(new Entry("bg-paris-boulevard","Paris Boulevard","City & travel",entries.size()));
  entries.add(new Entry("bg-new-york-rooftop","New York Rooftop","City & travel",entries.size()));
  entries.add(new Entry("bg-london-streets","London Streets","City & travel",entries.size()));
  entries.add(new Entry("bg-tokyo-night","Tokyo Night","City & travel",entries.size()));
  entries.add(new Entry("bg-santorini-steps","Santorini Steps","City & travel",entries.size()));
  entries.add(new Entry("bg-istanbul-terrace","Istanbul Terrace","City & travel",entries.size()));
  entries.add(new Entry("bg-venice-canal","Venice Canal","City & travel",entries.size()));
  entries.add(new Entry("bg-gold-lobby","Gold Lobby","Luxury interiors",entries.size()));
  entries.add(new Entry("bg-royal-palace","Royal Palace","Luxury interiors",entries.size()));
  entries.add(new Entry("bg-modern-mansion","Modern Mansion","Luxury interiors",entries.size()));
  entries.add(new Entry("bg-marble-staircase","Marble Staircase","Luxury interiors",entries.size()));
  entries.add(new Entry("bg-champagne-lounge","Champagne Lounge","Luxury interiors",entries.size()));
  entries.add(new Entry("bg-penthouse-night","Penthouse Night","Luxury interiors",entries.size()));
  entries.add(new Entry("bg-crystal-ballroom","Crystal Ballroom","Luxury interiors",entries.size()));
  entries.add(new Entry("bg-classic-salon","Classic Salon","Luxury interiors",entries.size()));
  entries.add(new Entry("bg-luxury-boutique","Luxury Boutique","Luxury interiors",entries.size()));
  entries.add(new Entry("bg-executive-office","Executive Office","Luxury interiors",entries.size()));
  entries.add(new Entry("bg-white-cyclorama","White Cyclorama","Studio & work",entries.size()));
  entries.add(new Entry("bg-black-studio","Black Studio","Studio & work",entries.size()));
  entries.add(new Entry("bg-soft-pink-studio","Soft Pink Studio","Studio & work",entries.size()));
  entries.add(new Entry("bg-blue-studio","Blue Studio","Studio & work",entries.size()));
  entries.add(new Entry("bg-neutral-editorial","Neutral Editorial","Studio & work",entries.size()));
  entries.add(new Entry("bg-podcast-studio","Podcast Studio","Studio & work",entries.size()));
  entries.add(new Entry("bg-creator-desk","Creator Desk","Studio & work",entries.size()));
  entries.add(new Entry("bg-office-daylight","Office Daylight","Studio & work",entries.size()));
  entries.add(new Entry("bg-makeup-studio","Makeup Studio","Studio & work",entries.size()));
  entries.add(new Entry("bg-fashion-runway","Fashion Runway","Studio & work",entries.size()));
  entries.add(new Entry("bg-wedding-garden","Wedding Garden","Events & leisure",entries.size()));
  entries.add(new Entry("bg-celebration-hall","Celebration Hall","Events & leisure",entries.size()));
  entries.add(new Entry("bg-red-carpet","Red Carpet","Events & leisure",entries.size()));
  entries.add(new Entry("bg-concert-stage","Concert Stage","Events & leisure",entries.size()));
  entries.add(new Entry("bg-rooftop-party","Rooftop Party","Events & leisure",entries.size()));
  entries.add(new Entry("bg-beach-cabana","Beach Cabana","Events & leisure",entries.size()));
  entries.add(new Entry("bg-pool-terrace","Pool Terrace","Events & leisure",entries.size()));
  entries.add(new Entry("bg-gym-strength","Gym Strength","Events & leisure",entries.size()));
  entries.add(new Entry("bg-yoga-sanctuary","Yoga Sanctuary","Events & leisure",entries.size()));
  entries.add(new Entry("bg-race-track","Race Track","Events & leisure",entries.size()));
  entries.add(new Entry("bg-pastel-dream","Pastel Dream","Creative",entries.size()));
  entries.add(new Entry("bg-cyber-neon","Cyber Neon","Creative",entries.size()));
  entries.add(new Entry("bg-gold-geometry","Gold Geometry","Creative",entries.size()));
  entries.add(new Entry("bg-coral-pop","Coral Pop","Creative",entries.size()));
  entries.add(new Entry("bg-ice-palace","Ice Palace","Creative",entries.size()));
  entries.add(new Entry("bg-vintage-cinema","Vintage Cinema","Creative",entries.size()));
  entries.add(new Entry("bg-boho-retreat","Boho Retreat","Creative",entries.size()));
  entries.add(new Entry("bg-arabian-majlis","Arabian Majlis","Creative",entries.size()));
  entries.add(new Entry("bg-space-observatory","Space Observatory","Creative",entries.size()));
  entries.add(new Entry("bg-art-gallery","Art Gallery","Creative",entries.size()));
  ALL=entries.toArray(new Entry[0]);
 }
 static String[] categories(){
  LinkedHashSet<String> names=new LinkedHashSet<>();names.add("All");for(Entry e:ALL)names.add(e.category);
  return names.toArray(new String[0]);
 }
}
