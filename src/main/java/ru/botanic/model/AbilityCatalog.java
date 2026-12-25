package ru.botanic.model;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class AbilityCatalog {
    private static final List<AbilityInfo> ALL = new ArrayList<>();
    private static final AbilityInfo[] BY_LEVEL = new AbilityInfo[21];

    public static String setting(String key) {
        double value = ru.botanic.RPGPlugin.inst().getConfig().getDouble("botanic." + key);
        return java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString().replace('.',',');
    }

    public static void configure() {
        ALL.clear();
        add(new AbilityInfo(1, "Зелёный палец", "Ботаник (путь 0–5)", Material.WHEAT_SEEDS,
                "Пассивный навык", false, "Работает автоматически для посевов, посаженных тобой.",
                List.of("Посаженные тобой культуры", "растут на +5% быстрее."),
                List.of("<white>• Твои посевы, посаженные лично тобой,</white>",
                        "<white>  растут на <yellow>+5% скорости</yellow>.</white>",
                        "<gray>Точный механизм:</gray>",
                        "<gray>за каждый тик роста ты получаешь 5% шанс</gray>",
                        "<gray>доборной стадии (накопительный счётчик —</gray>",
                        "<gray>доли не сгорают!).</gray>",
                        "<gray>Работает для всех культур в ванильном мире,</gray>",
                        "<gray>не требует предметов в руках.</gray>")));

        add(new AbilityInfo(2, "Компостер-самоучка", "Ботаник (путь 0–5)", Material.COMPOSTER,
                "Рецепт + предмет • ПКМ", false, "ПКМ с «Самоучка-компостом» в руке (по блоку или воздуху).",
                List.of("Крафт: 4 гнилой плоти + 4 листвы →", "Самоучка-компост (даёт костную муку!)."),
                List.of("<white>• Рецепт (ур. 2): <yellow>4 гнилой плоти + 4 листвы</yellow></white>",
                        "<gray>  (любые листья! Крафт — Самоучка-компост).</gray>",
                        "<white>• Ванильный компостер не нужен!</white>",
                        "<white>• ПКМ с компостом в руке мгновенно</white>",
                        "<white>  перерабатывает его в костную муку:</white>",
                        "<yellow>  → 1 костная мука гарантированно</yellow>",
                        "<green>  → +10% шанс ещё одной («10% → костная»)!</green>",
                        "<gray>  Частицы брожения, звук, в инвентарь сразу.</gray>")));

        add(new AbilityInfo(3, "Травник", "Ботаник (путь 0–5)", Material.LARGE_FERN,
                "Пассивный навык (эликсиры)", false, "Выпей обычный настой Регенерации или Ночного зрения.",
                List.of("Настои Регенерации и Ночного зрения:", "+20% длительности и +1 ур. (макс. II)."),
                List.of("<white>• Выпивая флаконы</white> <green>Регенерации</green>",
                        "<white>  или</white> <blue>Ночного зрения</blue><white>, Ботаник ур. 3+</white>",
                        "<white>  получает усиленный эффект:</white>",
                        "<yellow>  +20% к длительности эффекта</yellow>",
                        "<green>  +1 уровень эффекта (максимум уровень II)</green>",
                        "<gray>  Уже имеющий II уровень не выше II станет —</gray>",
                        "<gray>  лимит ровно II строго соблюдается.</gray>")));

        add(new AbilityInfo(4, "Корневое чутьё", "Ботаник (путь 0–5)", Material.CARROT,
                "Активный • ПКМ по грядке", false, "ПКМ (не приседая) по блоку земли/грядки (FARMLAND).",
                List.of("ПКМ по грядке подсвечивает частицами", "все зрелые посевы вокруг на 5 сек."),
                List.of("<white>• Нажми <yellow>ПКМ по блоку FARMLAND</yellow> (грядке)</white>",
                        "<white>  в радиусе 6 блоков вокруг неё.</white>",
                        "<green>• Все созревшие культуры засияют</green>",
                        "<green>  частицами и искрами на 5 секунд!</green>",
                        "<gray>• В actionbar (над панелью предметов) будет</gray>",
                        "<gray>  показано, сколько зрелого урожая найдено.</gray>",
                        "<gray>• Не тратит предметы и не ломает блоки.</gray>")));

        add(new AbilityInfo(5, "Хранитель Грядки", "Садовод ★ (Botanic 0–5)", Material.WHEAT,
                "Аура + пассивка + ступень ★", true, "Аура 5×5 и шанс двойного дропа работают сами.",
                List.of("Аура 5×5: +15% роста • Сбор: 3% ×2 дроп.", "Открывает ветку «Садовод» и Мотыгу ×2."),
                List.of("<gold>★ Звёздная ступень пути — «Садовод»!</gold>",
                        "<green>• Постоянная аура 5×5</green> <white>(±2 блока от тебя):</white>",
                        "<yellow>  культуры растут на +15% быстрее</yellow>",
                        "<yellow>• При сборе зрелого урожая — 3% шанс</yellow>",
                        "<yellow>  выбить двойной (×2) дроп с культуры!</yellow>",
                        "<white>• Рецепт класса: «Мотыга ×2» (ур. 5) —</white>",
                        "<gray>  вокруг незеритовой мотыги в центре верстака</gray>",
                        "<gray>  кольцо из 8 незеритовых слитков.</gray>",
                        "<gray>  Ступень «Садовод» открывается автоматически.</gray>")));

        add(new AbilityInfo(6, "Пчелиный друг", "Садовод", Material.HONEY_BOTTLE,
                "Пассивный навык + сбор мёда", false, "Подходи к пчёлам и собирай мёд стеклянной бутылочкой.",
                List.of("Пчёлы тебя не атакуют, +1 мёд с улья,", "а мёд лечит 1 сердце (+2 HP)."),
                List.of("<yellow>• Пчёлы никогда не агрятся на тебя</yellow>",
                        "<gray>  и не дерутся при сборе мёда с ульев.</gray>",
                        "<white>• Сбор мёда <gold>стеклянной бутылочкой</gold> с полного</white>",
                        "<white>  улья/пчелиного гнезда даёт <yellow>+1 бутылочку</yellow></white>",
                        "<white>  бонусом (итого 2 бутылочки мёда)!</white>",
                        "<red>• Выпитый мёд лечит тебя на 1 сердце</red>",
                        "<red>  (+2 HP здоровья мгновенно).</red>")));

        add(new AbilityInfo(7, "Сборщик семян", "Садовод", Material.PUMPKIN_SEEDS,
                "Пассивный навык (шансы при сборе)", false, "Собирай зрелый урожай вручную или инструментами.",
                List.of("15% шанс вернуть семена при сборе", "и 5% шанс найти редкие семена."),
                List.of("<green>• Собирая зрелый урожай (только созревшие!),</green>",
                        "<yellow>  с шансом 15% возвращаются семена этой</yellow>",
                        "<yellow>  самой культуры (пшеницы, моркови и т.д.).</yellow>",
                        "<gold>• И ещё с шансом 5% выпадают «редкие семена»:</gold>",
                        "<white>  тыквенные, арбузные или свекольные!</white>",
                        "<gray>• Бонусы летят сразу к тебе на землю —</gray>",
                        "<gray>  собери их как обычный дроп.</gray>")));

        add(new AbilityInfo(8, "Быстрые руки", "Садовод", Material.FEATHER,
                "Пассивка + быстрый сбор ПКМ", false, "ПКМ по зрелой культуре — мгновенный сбор с пересадкой.",
                List.of("+10% скорости работы/добычи и быстрый", "сбор зрелых культур сразу на корню."),
                List.of("<yellow>• +10% к скорости добычи и ломания блоков</yellow>",
                        "<gray>  (постоянный модификатор BLOCK_BREAK_SPEED —</gray>",
                        "<gray>  копать землю и работать грядками легче!).</gray>",
                        "<green>• ПКМ по созревшей культуре: мгновенно</green>",
                        "<green>  собирает урожай и пересаживает посев на корню</green>",
                        "<gray>  (пересадка бесплатная и не даёт +4 XP за посадку —</gray>",
                        "<gray>  анти-эксплойт против бесконечного фарма).</gray>")));

        add(new AbilityInfo(9, "Настойщик", "Садовод", Material.BREWING_STAND,
                "2 новых рецепта • Зелья Ботаника", false, "Скрафти в верстаке (см. «Рецепты» в /rpg) и выпей ПКМ.",
                List.of("«Сок жизни» (Регенерация + Сытость)", "и «Травяной щит» (Поглощение 4 сердца)."),
                List.of("<white>• Новый рецепт 1: «Сок жизни» (ур. 9)</white>",
                        "<gray>  Крафт: флакон POTION + золотая морковь</gray>",
                        "<gray>  + сладкие ягоды. Питьё даёт:</gray>",
                        "<#FF7EB6>  Регенерация II на 10 секунд</#FF7EB6>",
                        "<gold>  + Насыщение (полная сытость)!</gold>",
                        "<white>• Новый рецепт 2: «Травяной щит» (ур. 9)</white>",
                        "<gray>  Крафт: флакон POTION + соты + моховой блок.</gray>",
                        "<green>  Поглощение II: щит 4 сердца (8 HP) на 30 с!</green>",
                        "<red>• Пьют ТОЛЬКО Ботаники 9+ уровня.</red>")));

        add(new AbilityInfo(10, "Дух Природы", "Друид ★ (сводка: Biomant 10)", Material.AMETHYST_SHARD,
                "Призыв • "+setting("spirit.duration-seconds")+" с • КД "+setting("spirit.cooldown-seconds")+" с", true, "/rpg cast spirit или кнопка в /rpg («Активные умения»).",
                List.of("Призыв духа на "+setting("spirit.duration-seconds")+" с в радиусе "+setting("spirit.radius")+" бл.: сбор и посадка.", "Работает спокойнее • КД "+setting("spirit.cooldown-seconds")+" с."),
                List.of("<gold>★ Открывает ветку «Друид» (в сводке Biomant 10).</gold>",
                        "<white>• Призывает светящегося Духа Природы</white>",
                        "<yellow>  длительностью <b>"+setting("spirit.duration-seconds")+" с</b>.</yellow>",
                        "<green>• В радиусе "+setting("spirit.radius")+" блоков от места призыва дух</green>",
                        "<green>  автоматически собирает зрелые посевы</green>",
                        "<green>  (сбрасывая дроп рядом) и сажает семена</green>",
                        "<green>  пшеницы на свободные грядки FARMLAND!</green>",
                        "<gray>• Работает в спокойном темпе: раз в "+setting("spirit.interval-seconds")+" с.</gray>",
                        "<yellow>• Перезарядка: "+setting("spirit.cooldown-seconds")+" с.</yellow>",
                        "<gray>• Анти-AFK: сбор духом не приносит опыт.</gray>",
                        "",
                        "<gold>✦ Подарок 10 уровня: рецепт «Топор ×2»!</gold>",
                        "<gray>  Рубит брёвна с дропом ×2 (двойная древесина),</gray>",
                        "<gray>  а ПКМ по саженцу мгновенно растит дерево</gray>",
                        "<gray>  (тратит 3 прочности; саженец не теряется</gray>",
                        "<gray>   при отказе генерации). Крафт: топор в</gray>",
                        "<gray>  центре, вокруг кольцом 8 незерит. слитков.</gray>")));

        add(new AbilityInfo(11, "Грибной шёпот", "Друид • Ауры природы", Material.RED_MUSHROOM,
                "ПКМ по грибу + аура мицелия", false, "ПКМ по маленькому грибу; стой на мицелии для зрения.",
                List.of("Мгновенный рост огромных грибов ПКМ.", "Мицелий под ногами даёт зрение на 10 с."),
                List.of("<white>• <red>Красный</red> или <gray>коричневый гриб</gray> при ПКМ на нём</white>",
                        "<white>  мгновенно вырастает в огромный гриб!</white>",
                        "<gray>  Только если растёт на земле/траве/мицелии.</gray>",
                        "<gray>  Не тратит костную муку — живая сила!</gray>",
                        "<blue>• Мицелий под ногами дарит</blue>",
                        "<blue>  Ночное зрение длительностью 10 секунд</blue>",
                        "<gray>  (обновляется, пока стоишь на мицелии).</gray>")));

        add(new AbilityInfo(12, "Удобрение-мастер", "Друид • Магия урожая", Material.BONE_MEAL,
                "Пассивка для костной муки", false, "Примени обычную костную муку (ПКМ) по посевам.",
                List.of("Одна костная мука удобряет цель и ещё", "3 ближайшие культуры вокруг!"),
                List.of("<white>• Когда ты используешь</white> <yellow>костную муку</yellow>",
                        "<white>  по посеву (или рядом с ним), она</white>",
                        "<white>  удобряет <yellow>цель + 3 ближайшие культуры</yellow>:</white>",
                        "<green>  1) целевой посев, по которому кликнули</green>",
                        "<green>  2) + 3 ближайших культуры в радиусе 3 блоков</green>",
                        "<gray>• Расходуется всего 1 костная мука —</gray>",
                        "<gray>  соседние 3 культуры удобряются даром!</gray>",
                        "<gray>• Защищено от повторного срабатывания</gray>",
                        "<gray>  (рекурсии нет — рост идёт одним пакетом).</gray>")));

        add(new AbilityInfo(13, "Стойкость к ядам", "Друид • Защита природы", Material.SPIDER_EYE,
                "Пассивная защита", false, "Постоянно действует на тебя.",
                List.of("−50% урона от яда и голода,", "длительность отравления вдвое меньше."),
                List.of("<green>• Урон от отравления (Яд) снижен на 50%</green>",
                        "<green>• Урон от голода (Starvation) снижен на 50%</green>",
                        "<green>• Длительность любого эффекта Яда,</green>",
                        "<green>  наложенного на тебя, сокращается вдвое!</green>",
                        "<gray>Работает и против ведьм, и от пауков-пещерников,</gray>",
                        "<gray>и от зельеварения — где угодно.</gray>")));

        add(new AbilityInfo(14, "Зелёный щит", "Друид • Охрана жизни", Material.VINE,
                "Срабатывает автоматически • КД "+setting("shield.cooldown-seconds")+" с", false, "Срабатывает само, когда здоровье падает ниже "+setting("shield.health-percent")+"%.",
                List.of("Ниже "+setting("shield.health-percent")+"% HP: лианы вокруг и замедление", "врагов на "+setting("shield.duration-seconds")+" с. Перезарядка "+setting("shield.cooldown-seconds")+" с."),
                List.of("<green>• Срабатывает автоматически при HP ниже "+setting("shield.health-percent")+"%</green>",
                        "<gray>  от максимального здоровья!</gray>",
                        "<white>• Вокруг тебя на "+setting("shield.duration-seconds")+" с вырастают</white>",
                        "<white>  живые лианы (кольцом, без ущерба блокам).</white>",
                        "<yellow>• Все враждебные мобы поблизости получают</yellow>",
                        "<yellow>  замедление (Slowness II) на "+setting("shield.duration-seconds")+" с!</yellow>",
                        "<red>• Перезарядка: "+setting("shield.cooldown-seconds")+" с.</red>")));

        add(new AbilityInfo(15, "Цветение", "Биомант ★ (сводка: Avatar 15)", Material.PINK_PETALS,
                "УЛЬТА ★ • Shift+ПКМ • "+setting("bloom.duration-seconds")+" с • КД "+setting("bloom.cooldown-seconds")+" с", true, "Shift+ПКМ (без Сферы Природы), /rpg cast bloom или GUI.",
                List.of("Ульта на "+setting("bloom.duration-seconds")+" с: рост ×3 в радиусе "+setting("bloom.radius")+",", "Регенерация II. Открывает «Биомант»."),
                List.of("<gold>★ Открывает ветку «Биомант» (сводка: Avatar 15).</gold>",
                        "<#FF7EB6><b>УЛЬТА «ЦВЕТЕНИЕ»</b></#FF7EB6>",
                        "<white>• Применение: <#FF7EB6>Shift+ПКМ</#FF7EB6> (присесть и ПКМ —</white>",
                        "<gray>  кроме Сферы Природы или компоста в руке),</gray>",
                        "<gray>  либо команда /rpg cast bloom, либо кнопка GUI.</gray>",
                        "<#FF7EB6>• На "+setting("bloom.duration-seconds")+" с культуры в радиусе "+setting("bloom.radius")+" блоков</#FF7EB6>",
                        "<#FF7EB6>  растут втрое быстрее (×3) и расцветают!</#FF7EB6>",
                        "<#FF7EB6>• Ты получаешь Регенерацию II на "+setting("bloom.duration-seconds")+" с!</#FF7EB6>",
                        "<red>• Перезарядка: "+setting("bloom.cooldown-seconds")+" с.</red>")));

        add(new AbilityInfo(16, "Симбиоз", "Путь к Аватару (16–20)", Material.GLOW_BERRIES,
                "Пассивная связь + Травяной корм", false, "ПКМ «Травяным кормом» по волку или кошке.",
                List.of("С питомцем/духом рядом +10% ко всем", "статам. Корм приручает волка и кошку."),
                List.of("<green>• Прирученный питомец в радиусе 32 блоков</green>",
                        "<green>  или твой активный Дух Природы включают</green>",
                        "<yellow>  Симбиоз: +10% к характеристикам!</yellow>",
                        "<gray>  Усиливаются: макс. здоровье, скорость бега,</gray>",
                        "<gray>  урон атаки и скорость атаки.</gray>",
                        "<white>• «Травяной корм» (крафт с ур. 16): ПКМ по</white>",
                        "<white>  волку или кошке — мгновенное приручение!</white>",
                        "<gray>  Подходит для первого питомца и лечения.</gray>")));

        add(new AbilityInfo(17, "Сборщик даров", "Путь к Аватару (16–20)", Material.EMERALD,
                "Пассивный шанс на подарок", false, "Собирай зрелый урожай — дары выпадают сами.",
                List.of("10% шанс «Дара Природы» при сборе:", "изумруд, золотое яблоко, редкие семена."),
                List.of("<gold>• Собирая зрелые культуры, с шансом 10%</gold>",
                        "<gold>  получаешь чудесный подарок леса:</gold>",
                        "<green>  «Дар Природы» — что внутри?</green>",
                        "<green>  • Изумруд</green>",
                        "<yellow>  • Золотое яблоко</yellow>",
                        "<light_purple>  • Редкие семена (тыква, арбуз или свёкла)</light_purple>",
                        "<gray>• Сопровождается магическими искрами</gray>",
                        "<gray>  и праздничным звуком сбора.</gray>")));

        add(new AbilityInfo(18, "Мастер-садовник", "Путь к Аватару (16–20)", Material.GRASS_BLOCK,
                "Пассивка гидропоники • Посадка ПКМ", false, "ПКМ (не приседая) с семенами по ВЕРХУ любого твёрдого блока (кроме грядки).",
                List.of("Гидропоника: сажай на верх любого", "твёрдого блока — даже в Аду и Энде!"),
                List.of("<green>• Теперь тебе не нужна обычная грядка и вода!</green>",
                        "<white>• Возьми семена пшеницы, морковь, картофель</white>",
                        "<white>  или семена свёклы и нажми <yellow>ПКМ по ВЕРХУ</yellow></white>",
                        "<white>  любого <yellow>твёрдого блока</yellow> (кроме грядки).</white>",
                        "<yellow>• Посев появляется на блоке ВЫШЕ (UP)</yellow>",
                        "<yellow>  и растёт в любом мире: Верхний, Нижний</yellow>",
                        "<yellow>  (Ад, на незеррак или любой камень) и Энд!</yellow>",
                        "<gray>• Места посадки сохраняются на диске,</gray>",
                        "<gray>  а физика, вода и погода не срывают посев</gray>",
                        "<gray>  (пока ты сам не соберёшь/сломаешь его)!</gray>")));

        add(new AbilityInfo(19, "Природная регенерация", "Путь к Аватару (16–20)", Material.GOLDEN_APPLE,
                "Пассивная регенерация вне боя", false, "Отойди от боя на 8 секунд — травы сами лечат тебя.",
                List.of("Вне боя: +1 HP каждые 2 сек;", "стоя на траве или листве — +2 HP!"),
                List.of("<green>• Вне боя (8 секунд без нанесения и получения</green>",
                        "<green>  урона) ты автоматически восстанавливаешь:</green>",
                        "<white>  +1 HP (полсердца) каждые 2 секунды.</white>",
                        "<white>• А если стоишь прямо на блоке травы</white>",
                        "<yellow>  (GRASS_BLOCK) или на листве —</yellow>",
                        "<green><b>  +2 HP (1 сердце) каждые 2 секунды!</b></green>",
                        "<gray>• Пока ты в бою, природная регенерация спит.</gray>")));

        add(new AbilityInfo(20, "Аватар Природы", "Вершина: Аватар Природы ★ (Druid 20)", Material.NETHER_STAR,
                "Легендарная пассивка + УЛЬТА «Лес»", true, "Постоянная аура; ульта «Лес»: /rpg ult, /rpg cast forest или ПКМ Сферой без Shift.",
                List.of("Аура 15×15 (+25% рост, +10% дроп).", "Ульта «Лес»: ×2 бег, ×5 плавание ("+setting("forest.duration-seconds")+" с)."),
                List.of("<gold>★ ВЕРШИНА ПУТИ — «Аватар Природы»!</gold>",
                        "<gray>  (итоговая сводка: Druid 20 — всё вместе и поддержка)</gray>",
                        "<green>• Постоянная аура 15×15 (±7 блоков):</green>",
                        "<yellow>  +25% скорости роста и +10% к дропу урожая!</yellow>",
                        "<#FF7EB6>• Ты и союзники (игроки) в ауре получают</#FF7EB6>",
                        "<#FF7EB6>  Регенерацию I постоянно!</#FF7EB6>",
                        "<green>• УЛЬТА «Лес» (/rpg ult, /rpg cast forest,</green>",
                        "<green>  ПКМ Сферой без Shift или кнопка GUI): "+setting("forest.duration-seconds")+" с</green>",
                        "<green>  лозы-щиты (Поглощение), лечение союзников</green>",
                        "<green>  ("+setting("forest.heal-hp")+" HP каждые "+setting("forest.interval-seconds")+" с) и замедление врагов!</green>",
                        "<aqua>• На время «Леса» ты получаешь скорость:</aqua>",
                        "<aqua>  <b>×2 бег на суше</b> и <b>×5 плавание в воде</b>!</aqua>",
                        "<gray>• По окончании скорость возвращается.</gray>",
                        "<red>• Перезарядка ульты: "+setting("forest.cooldown-seconds")+" с.</red>",
                        "<aqua>• Сфера Природы в любой руке + Shift+ПКМ:</aqua>",
                        "<aqua>  пшеница и овощи в радиусе "+setting("sphere.radius")+" сразу зрелые</aqua>",
                        "<aqua>  (перезарядка Сферы всего "+setting("sphere.cooldown-seconds")+" с!).</aqua>",
                        "<aqua>• Ореол частиц Аватара Природы!</aqua>")));

        for (AbilityInfo info : ALL) {
            BY_LEVEL[info.getLevel()] = info;
        }
    }

    private AbilityCatalog() {}

    private static void add(AbilityInfo info) {
        ALL.add(info);
    }

    public static List<AbilityInfo> all() {
        return Collections.unmodifiableList(ALL);
    }

    public static AbilityInfo byLevel(int level) {
        if (level < 1 || level > 20) return null;
        return BY_LEVEL[level];
    }

    /** Имя ступени для текущего уровня игрока (для профиля и GUI). */
    public static String milestoneNameForLevel(int level) {
        if (level >= 20) return "<gold>Аватар Природы</gold>";
        if (level >= 15) return "<light_purple>Биомант</light_purple>";
        if (level >= 10) return "<aqua>Друид</aqua>";
        if (level >= 5) return "<green>Садовод</green>";
        return "<green>Ботаник</green> <gray>(путь 0–5)</gray>";
    }

    public static String plainMilestoneName(int level) {
        if (level >= 20) return "Аватар Природы";
        if (level >= 15) return "Биомант";
        if (level >= 10) return "Друид";
        if (level >= 5) return "Садовод";
        return "Ботаник";
    }

    public static Material branchIcon(int milestoneLevel) {
        return switch (milestoneLevel) {
            case 5 -> Material.WHEAT;
            case 10 -> Material.AMETHYST_SHARD;
            case 15 -> Material.PINK_PETALS;
            case 20 -> Material.NETHER_STAR;
            default -> Material.OAK_SAPLING;
        };
    }
}
