; Robot Hop for NES. Assemble with build.sh. gbc.asm is the same game for Game Boy Color.

PAD_RIGHT = $01
PAD_LEFT  = $02
PAD_START = $10
PAD_SELECT = $20
PAD_B     = $40
PAD_A     = $80

OAM   = $0200
SAVE  = $6000           ; battery memory: "RH1", then the best score's three digits
DIM   = 24              ; tiles from a dim button to the same button lit
RIGHT_EDGE = 240
JUMP  = $FB00           ; -5 pixels a frame, in 8.8 fixed point
GRAVITY = $0040

.segment "HEADER"
  .byte "NES", $1A, 1, 1, $03, 0      ; 16K program, 8K tiles, battery, side-by-side screens
  .res 8, 0

.segment "ZEROPAGE"
frame:   .res 1
ready:   .res 1         ; set by the game when a frame is ready to show
pad:     .res 1
fresh:   .res 1         ; buttons that went down this frame
robot_x: .res 1
robot_y: .res 2         ; low byte is the fraction
speed:   .res 2
before:  .res 1         ; robot_y before moving
grounded: .res 1
facing:  .res 1         ; $40 flips the sprite
walking: .res 1
colour:  .res 1
gem:     .res 1
chime:   .res 1         ; frames until the gem's second note
score:   .res 3
best:    .res 3
music:   .res 1
beat:    .res 1
step:    .res 1
hud:     .res 40
temp:    .res 1
ptr:     .res 2

.segment "CODE"
reset:
  sei
  cld
  ldx #$40
  stx $4017
  ldx #$FF
  txs
  inx
  stx $2000
  stx $2001
  stx $4010
  bit $2002
: bit $2002
  bpl :-
  txa
: sta $00, x
  sta OAM, x
  inx
  bne :-
: bit $2002
  bpl :-

  lda #$3F
  sta $2006
  stx $2006
: lda palette, x
  sta $2007
  inx
  cpx #32
  bne :-

  lda #$20
  sta $2006
  lda #0
  sta $2006
  sta ptr
  lda #>map
  sta ptr+1
  ldx #4
  ldy #0
: lda (ptr), y
  sta $2007
  iny
  bne :-
  inc ptr+1
  dex
  bne :-

  ldx #39
: lda hud_text, x
  sta hud, x
  dex
  bpl :-

  ; Load the best score, or start a new save.
  ldx #2
: lda SAVE, x
  cmp magic, x
  bne new_save
  dex
  bpl :-
  ldx #2
: lda SAVE+3, x
  sta best, x
  dex
  bpl :-
  bmi start
new_save:
  jsr write_save
start:
  lda #32
  sta robot_x
  lda #176
  sta robot_y+1
  lda #1
  sta music
  sta beat
  lda #$0F
  sta $4015
  lda #$88              ; show a new frame by interrupt, sprites from the second tile page
  sta $2000

main:
: lda ready
  bne :-
  inc frame
  jsr read_pad
  jsr options
  jsr move
  jsr collect
  jsr draw
  jsr sound
  inc ready
  jmp main

nmi:
  pha
  txa
  pha
  lda ready
  beq @done
  lda #0
  sta $2003
  lda #>OAM
  sta $4014
  lda #$20              ; score and buttons, on rows 2 and 3
  sta $2006
  lda #$46
  sta $2006
  ldx #0
: lda hud, x
  sta $2007
  inx
  cpx #20
  bne :-
  lda #$20
  sta $2006
  lda #$66
  sta $2006
: lda hud, x
  sta $2007
  inx
  cpx #40
  bne :-
  lda #0
  sta $2005
  sta $2005
  lda #$88
  sta $2000
  lda #$1E
  sta $2001
  lda #0
  sta ready
@done:
  pla
  tax
  pla
irq:
  rti

read_pad:
  lda pad
  sta temp
  lda #1
  sta $4016
  sta pad               ; the 1 falls out of the top after eight reads
  lsr a
  sta $4016
: lda $4016
  and #3
  cmp #1
  rol pad
  bcc :-
  lda temp
  eor #$FF
  and pad
  sta fresh
  rts

options:
  lda fresh
  and #PAD_SELECT
  beq :++
  inc colour
  lda colour
  cmp #3
  bne :+
  lda #0
  sta colour
: 
: lda fresh
  and #PAD_START
  beq :+
  lda music
  eor #1
  sta music
: rts

move:
  ldx #1                ; B runs
  bit pad
  bvc :+
  inx
: lda #0
  sta walking
@step:
  lda pad
  and #PAD_RIGHT
  beq :+
  lda #0
  sta facing
  inc walking
  lda robot_x
  cmp #RIGHT_EDGE
  beq :+
  inc robot_x
: lda pad
  and #PAD_LEFT
  beq :+
  lda #$40
  sta facing
  inc walking
  lda robot_x
  beq :+
  dec robot_x
: dex
  bne @step

  lda fresh
  bpl @fall
  lda grounded
  beq @fall
  lda #<JUMP
  sta speed
  lda #>JUMP
  sta speed+1
  lda #$84
  sta $4000
  lda #$9B              ; slide the pitch up
  sta $4001
  lda notes+32
  sta $4002
  lda notes+33
  ora #$08
  sta $4003
@fall:
  lda robot_y+1
  sta before
  clc
  lda speed
  adc #<GRAVITY
  sta speed
  lda speed+1
  adc #>GRAVITY
  sta speed+1
  clc
  lda robot_y
  adc speed
  sta robot_y
  lda robot_y+1
  adc speed+1
  sta robot_y+1

  lda #0
  sta grounded
  lda speed+1
  bmi @done
  ldx #0                ; land on the first floor crossed on the way down
@floor:
  lda robot_x
  cmp floors, x
  bcc @next
  cmp floors+1, x
  bcs @next
  lda floors+2, x
  cmp before
  bcc @next
  cmp robot_y+1
  beq @land
  bcs @next
@land:
  sta robot_y+1
  lda #0
  sta robot_y
  sta speed
  sta speed+1
  inc grounded
  rts
@next:
  inx
  inx
  inx
  cpx #floors_end - floors
  bne @floor
@done:
  rts

collect:
  lda gem
  asl a
  tay
  lda robot_x
  clc
  adc #4
  sec
  sbc gems, y
  bcs :+
  eor #$FF
  adc #1
: cmp #11
  bcs @done
  lda robot_y+1
  clc
  adc #4
  sec
  sbc gems+1, y
  bcs :+
  eor #$FF
  adc #1
: cmp #11
  bcs @done

  inc gem
  lda gem
  cmp #6
  bne :+
  lda #0
  sta gem
: ldx #2                ; add one, a digit at a time
: inc score, x
  lda score, x
  cmp #10
  bne :+
  lda #0
  sta score, x
  dex
  bpl :-
: lda #6
  sta chime
  ldx #34
  jsr ding

  ldx #0
: lda score, x
  cmp best, x
  bcc @done
  bne @record
  inx
  cpx #3
  bne :-
@done:
  rts
@record:
  ldx #2
: lda score, x
  sta best, x
  dex
  bpl :-
write_save:
  ldx #2
: lda best, x
  sta SAVE+3, x
  lda magic, x
  sta SAVE, x
  dex
  bpl :-
  rts

ding:                   ; X is the note's offset
  lda #$86
  sta $4000
  lda #$08
  sta $4001
  lda notes, x
  sta $4002
  lda notes+1, x
  ora #$08
  sta $4003
  rts

draw:
  ldx #2
: lda score, x
  clc
  adc #1
  sta hud+5, x
  lda best, x
  clc
  adc #1
  sta hud+17, x
  dex
  bpl :-
  ldx #19               ; light up the buttons being held
: lda hud_text+20, x
  sta hud+20, x
  lda keys, x
  and pad
  beq :+
  lda hud_text+20, x
  clc
  adc #DIM
  sta hud+20, x
: dex
  bpl :--

  lda #8                ; pick the pose: jump, step or stand
  ldx grounded
  beq :+
  lda #0
  ldx walking
  beq :+
  lda robot_x
  and #8
  lsr a
: ldx facing
  beq :+
  ora #1                ; flipped, so the right half goes first
: sta temp
  ldx #0
  ldy #0
@tile:
  lda robot_y+1
  clc
  adc tile_y, y
  sec
  sbc #1
  sta OAM, x
  lda temp
  eor tile_order, y
  sta OAM+1, x
  lda facing
  ora colour
  sta OAM+2, x
  lda robot_x
  clc
  adc tile_x, y
  sta OAM+3, x
  inx
  inx
  inx
  inx
  iny
  cpy #4
  bne @tile

  lda gem
  asl a
  tay
  lda frame             ; bob up and down
  lsr a
  lsr a
  lsr a
  lsr a
  and #1
  clc
  adc gems+1, y
  sta OAM+16
  lda #12
  sta OAM+17
  lda #3
  sta OAM+18
  lda gems, y
  sta OAM+19
  lda #$F0              ; keep the other sprites off screen
  ldx #20
: sta OAM, x
  inx
  bne :-
  rts

sound:
  lda chime
  beq :+
  dec chime
  bne :+
  ldx #36
  jsr ding
: lda music
  bne :+
  lda #$80
  sta $4008
  rts
: dec beat
  bne :+
  lda #12
  sta beat
  lda step
  asl a
  tax
  lda #$14
  sta $4008
  lda notes, x
  sta $400A
  lda notes+1, x
  ora #$08
  sta $400B
  inc step
  lda step
  and #15
  sta step
: rts

magic: .byte "RH1"
palette:
  .byte $21,$30,$11,$28, $21,$2A,$1A,$1C, $21,$3A,$27,$17, $21,$30,$30,$30
  .byte $21,$13,$30,$0F, $21,$27,$30,$0F, $21,$1C,$30,$0F, $21,$24,$30,$04
floors:                 ; left and right limits for robot_x, then robot_y when standing there
  .byte 36,108,136, 132,204,104, 0,255,176
floors_end:
gems:
  .byte 76,132, 172,100, 224,180, 120,136, 20,180, 196,76
tile_x: .byte 0,8,0,8
tile_y: .byte 0,0,8,8
tile_order: .byte 0,1,2,3
hud_text: .incbin "build/nes_hud.bin"
keys:   .incbin "build/nes_keys.bin"
notes:  .incbin "build/nes_notes.bin"
.align 256
map:    .incbin "build/nes_map.bin"

.segment "VECTORS"
  .word nmi, reset, irq

.segment "CHARS"
  .incbin "build/nes_tiles.bin"
