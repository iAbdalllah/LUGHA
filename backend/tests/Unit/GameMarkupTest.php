<?php

namespace Tests\Unit;

use App\Domain\Localization\GameMarkup;
use PHPUnit\Framework\TestCase;

class GameMarkupTest extends TestCase
{
    public function test_english_is_kept_as_it_appears_on_screen(): void
    {
        $this->assertSame('Press to browse the shop menu', GameMarkup::source('Press ~INPUT_SHOP_BUY|UrgentPulse~ to browse the shop menu'));
        $this->assertSame('Go to the gun shop. Buy a pistol', GameMarkup::source('Go to the ~BLIP_GUN~ ~b~gun shop~s~.~n~Buy a pistol'));
        $this->assertSame("We're done here", GameMarkup::source("~sl:0.05~We're done ~tone~here"));
        $this->assertSame('Bold text', GameMarkup::source('<b>Bold</b> text'));
        $this->assertSame('No codes at all', GameMarkup::source('No codes at all'));
    }

    public function test_arabic_shows_a_button_mark_and_real_line_breaks(): void
    {
        $this->assertSame('اضغط '.GameMarkup::BUTTON.' لتصفح قائمة الورشة', GameMarkup::target('اضغط ~INPUT_SHOP_BUY|UrgentPulse~ لتصفح قائمة الورشة'));
        $this->assertSame("روح لمحل السلاح.\nاشتر مسدس", GameMarkup::target('روح ~BLIP_GUN~ لمحل ~b~السلاح~s~.~n~اشتر مسدس'));
    }

    public function test_a_timed_line_becomes_one_entry_per_subtitle(): void
    {
        $pairs = GameMarkup::segments(
            "~sl:0:3.02~Rent's just a bullshit social construct anyways, my guy.~sl:0~Point is, fuck Brian.",
            '~sl:0:3.02~الإيجار أصلاً كلام زق.~sl:0~المهم، يلعن أبو برايان.');
        $this->assertSame([["Rent's just a bullshit social construct anyways, my guy.", 'الإيجار أصلاً كلام زق.', null], ['Point is, fuck Brian.', 'المهم، يلعن أبو برايان.', null]], $pairs);
        $this->assertCount(1, GameMarkup::segments('~sl:0~One.~sl:1~Two.', '~sl:0~واحد واثنين.'), 'unequal segments stay one line');
        $this->assertSame(42, GameMarkup::lineId(GameMarkup::segmentId(42, 3)));
        $this->assertSame(42, GameMarkup::lineId(GameMarkup::segmentId(42, 0)));
    }

    public function test_sound_cues_and_language_notes_are_not_on_screen(): void
    {
        $this->assertSame('All the time. You gonna have me howling to the moon, girl!', GameMarkup::source('All the time. You gonna have me howling to the moon, girl!~tone~ [howls] ~tone~'));
        $this->assertSame('دايم. بتخليني أعوي للقمر يا بنت!', GameMarkup::target('دايم. بتخليني أعوي للقمر يا بنت! ~tone~ [تعوي] ~tone~'));
        $this->assertSame('Alright, dude. Okay...', GameMarkup::source('In Spanish: Alright, dude. Okay...'));
        $this->assertSame('Where are you going?', GameMarkup::source('Unknown Language: Where are you going?'));
        $this->assertSame('Mission: Go to the shop', GameMarkup::source('Mission: Go to the shop'));
        $this->assertSame([['You think you can keep up?', 'تحسب إنك تقدر تجاريني؟', null], ['Not even.', 'ولا حتى.', null]],
            GameMarkup::segments('~sl:0:2.98~~tone~ [laughs] ~tone~You think you can keep up?~sl:0~Not even.', '~sl:0:2.98~~tone~ [يضحك] ~tone~تحسب إنك تقدر تجاريني؟~sl:0~ولا حتى.'));
    }

    public function test_keyword_colours_are_kept_for_new_apps(): void
    {
        $this->assertSame('اركب ~o~الطيارة~s~', GameMarkup::marked('اركب ~o~الطيارة~s~'));
        $this->assertSame('وقّف في الـ ~o~موقف~s~', GameMarkup::marked('وقّف في الـ ~o~موقف~s~'));
        $this->assertSame('عط ~o~أندريس~s~ مشروبه', GameMarkup::marked('عط ~o~أندريس~s~ مشروبه'));
        // Icons, line breaks and timing go as in target(); an unclosed colour is closed; spaces stay outside.
        $this->assertSame("روح لمحل ~b~السلاح~s~.\nاشتر ~o~مسدس~s~", GameMarkup::marked('روح ~BLIP_GUN~ لمحل ~b~السلاح~s~.~n~اشتر ~o~ مسدس'));
        // The plain Arabic is the marked one without its codes.
        $this->assertSame(GameMarkup::target('خذ الـ ~o~شنطة~s~ و ~b~المفتاح~s~'), preg_replace('/~[a-z]~/', '', GameMarkup::marked('خذ الـ ~o~شنطة~s~ و ~b~المفتاح~s~')));
        // No keyword colour (grey speaker codes, timing only): nothing extra in the package.
        $this->assertNull(GameMarkup::marked('يا ساتر...~n~~m~يا زق...'));
        $this->assertNull(GameMarkup::marked('~sl:0~مرحبا'));
        $this->assertSame([['Get in the plane', 'اركب الطيارة', 'اركب ~o~الطيارة~s~']], GameMarkup::segments('Get in the ~o~plane~s~', 'اركب ~o~الطيارة~s~'));
    }

    public function test_game_emoji_become_real_emoji_and_social_lines_are_labelled(): void
    {
        $this->assertSame('الدهن قوي 🔥 🔥', GameMarkup::target('الدهن قوي ~BLIP_EMOJI_FIRE~ ~BLIP_EMOJI_FIRE~'));
        $this->assertSame('عنده لبس واحد 😭', GameMarkup::target('عنده لبس واحد ~BLIP_EMOJI_CRY~'));
        // Game-only icons have no emoji: dropped as before. The English never shows them as text.
        $this->assertSame('علاقة', GameMarkup::target('علاقة ~BLIP_EMOJI_RELATIONSHIP_04~'));
        $this->assertSame("Bro's got one outfit", GameMarkup::source("Bro's got one outfit ~BLIP_EMOJI_CRY~"));
        $this->assertSame('social', GameMarkup::screen('Pack=Core; Table=C1092; Group=Mạng xã hội | Core C1092; Hash'));
        $this->assertNull(GameMarkup::screen('Pack=Core; Table=S0849; Group=Thoại | Core S0849'));
        $this->assertNull(GameMarkup::screen(null));
        $this->assertSame('ui', GameMarkup::screen('Pack=Core; Group=Giao diện | Core X'));
        $this->assertSame('items', GameMarkup::screen('Pack=Core; Group=Vật phẩm | Core X'));
        $this->assertSame('help', GameMarkup::screen('Pack=Core; Group=Hướng dẫn | Core X'));
        $this->assertNull(GameMarkup::screen('Pack=Core; Group=Phụ đề hội thoại | Core X'));
    }
}
