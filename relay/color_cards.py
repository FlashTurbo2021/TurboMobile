"""Private hands and server-authoritative moves for the color matching game."""

from secrets import SystemRandom

from four import Match

COLORS, KINDS, SKIP, PICK_TWO = 4, 11, 9, 10
WILD = COLORS * KINDS
DRAW = (WILD + 1) * COLORS


class ColorCardsMatch(Match):
    move_action = 'play'
    move_field = 'cell'

    def __post_init__(self):
        self.random = SystemRandom()
        self.deck = list(range(WILD)) + [WILD] * COLORS
        self.random.shuffle(self.deck)
        self.hands = [[self.deck.pop() for _ in range(7)] for _ in range(2)]
        index = next(i for i, card in enumerate(self.deck) if card != WILD and card % KINDS < SKIP)
        self.pile = [self.deck.pop(index)]
        self.color = self.pile[-1] // KINDS
        self.passes = 0

    def draw(self, hand):
        if not self.deck and len(self.pile) > 1:
            self.deck, self.pile = self.pile[:-1], self.pile[-1:]
            self.random.shuffle(self.deck)
        if not self.deck:
            return False
        hand.append(self.deck.pop())
        return True

    def move(self, seat, choice):
        if self.state != 'playing' or seat != self.turn:
            raise ValueError('Сейчас ход соперника')
        if type(choice) is not int or not 0 <= choice <= DRAW:
            raise ValueError('Недопустимая карта')
        hand = self.hands[seat - 1]
        if choice == DRAW:
            self.passes = 0 if self.draw(hand) else self.passes + 1
            if self.passes >= 2:
                self.state = 'finished'
            self.turn = 3 - seat
            return
        card, shade = divmod(choice, COLORS)
        top = self.pile[-1]
        if (card not in hand or (card != WILD and shade) or
                (card != WILD and card // KINDS != self.color and (top == WILD or card % KINDS != top % KINDS))):
            raise ValueError('Выберите карту того же цвета или ранга')
        hand.remove(card)
        self.passes = 0
        self.pile.append(card)
        self.color = shade if card == WILD else card // KINDS
        if not hand:
            self.state, self.winner = 'finished', seat
        elif card == WILD or card % KINDS < SKIP:
            self.turn = 3 - seat
        elif card % KINDS == PICK_TWO:
            self.draw(self.hands[2 - seat])
            self.draw(self.hands[2 - seat])

    def view(self, actor):
        seat = self.players.index(actor) + 1
        return dict(id=self.id, peer=self.players[2 - seat], seat=seat, turn=self.turn,
                    winner=self.winner, state=self.state, board=self.hands[seat - 1].copy(),
                    revision=self.revision, color=self.color, top=self.pile[-1],
                    otherCount=len(self.hands[2 - seat]))
