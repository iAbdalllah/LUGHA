import 'package:flutter_test/flutter_test.dart';
import 'package:lugha_mobile/game_style.dart';

void main() {
  test('each kind of game text is recognised', () {
    // Cases from GTA VI screens.
    expect(elementKind(english: 'For the last fifteen years we have been sitting here', box: [0.3, 0.86, 0.4, 0.03], dialogueArea: true, speaker: 'Brian'), 'subtitle');
    expect(elementKind(english: 'RECENTER', box: [0.84, 0.77, 0.1, 0.02], dialogueArea: false), 'prompt');
    expect(elementKind(english: 'TAKE AMMO PACK (0/3)', box: [0.66, 0.91, 0.12, 0.02], dialogueArea: false), 'prompt');
    expect(elementKind(english: 'You can manage your loadout in your trunk', box: [0.02, 0.27, 0.22, 0.06], tone: [0x101418, 0xFFFFFF, 1, -1], dialogueArea: false), 'box');
    expect(elementKind(english: "Get in Brian's truck", box: [0.43, 0.94, 0.14, 0.025], tone: [0x556677, 0xFFFFFF, 0, -1], dialogueArea: false), 'objective');
    // A phone message or post (the package says it is on the social feed), even on a solid bubble.
    expect(elementKind(english: "Bro's got one outfit", box: [0.7, 0.4, 0.15, 0.03], tone: [0x2B6BE0, 0xFFFFFF, 1, -1], dialogueArea: false, scene: 'social'), 'message');
    expect(elementKind(english: 'A sign on a wall', box: [0.4, 0.3, 0.1, 0.02], tone: [0x556677, 0xFFFFFF, 0, -1], dialogueArea: false), 'plain');
  });

  test('a subtitle stays a subtitle without its speaker name', () {
    // Real play: "Kenton:" in pink on a bright boat was not read, and the line got the objective's frame.
    expect(elementKind(english: 'You gonna get us to the dive or not?', box: [0.415, 0.888, 0.22, 0.027], tone: [0xDDDDDD, 0xFFFFFF, 0, -1], dialogueArea: true), 'subtitle');
    expect(elementKind(english: 'Yeah, nailed it.', box: [0.45, 0.888, 0.1, 0.027], tone: [0x88AACC, 0xFFFFFF, 1, -1], dialogueArea: true), 'subtitle');
    expect(elementKind(english: "Get in Brian's truck", box: [0.43, 0.94, 0.14, 0.025], dialogueArea: true), 'objective');
  });

  test('text caught beside a subtitle is left out of it', () {
    final boxes = [[0.4, 0.86, 0.2, 0.03], [0.82, 0.87, 0.06, 0.02], [0.38, 0.89, 0.24, 0.03]];
    expect(centredLines([0, 1, 2], boxes), [0, 2]);
    expect(centredLines([1], boxes), [1]);
  });

  test('colours go to the TV as #RRGGBB, unknown ones are left out', () {
    expect(gameFields('subtitle', [0x000000, 0xFFFFFF, 0, 0xFF3FA4]), {'kind': 'subtitle', 'bg': '#000000', 'fg': '#FFFFFF', 'solid': false, 'name_color': '#FF3FA4'});
    expect(gameFields('plain', [-1, -1, 0, -1]), {'kind': 'plain', 'solid': false});
  });

  test('a hint card is not somebody called Tip, and one letter is not a subtitle', () {
    expect(elementKind(english: 'Tip: while out of sight, focus', box: [0.024, 0.282, 0.21, 0.079], tone: [0x101418, 0xFFFFFF, 1, -1], dialogueArea: false, speaker: 'Tip'), 'box');
    expect(isSpeck('N'), isTrue);
    expect(isSpeck('◆ O'), isTrue);
    expect(isSpeck('No.'), isFalse);
  });
}
