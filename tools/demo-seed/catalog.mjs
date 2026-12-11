// 演示用真实商品目录，图片仅用于展示
export const catalog = [
  {
    topCategoryId: 1,
    topCategoryName: '数码',
    stores: [
      {
        name: '极客数码旗舰店',
        description: '专注数码旗舰新品，正品行货极速发货',
        products: [
          { name: '华为 Mate 70 Pro', brand: 'HUAWEI', categoryId: 3, price: 6499.00, subtitle: '红枫原色影像，鸿蒙智能旗舰' },
          { name: '小米 15 Pro', brand: 'Xiaomi', categoryId: 3, price: 5299.00, subtitle: '徕卡光学镜头，骁龙旗舰性能' },
          { name: '荣耀 Magic7 Pro', brand: 'HONOR', categoryId: 3, price: 5699.00, subtitle: '鹰眼长焦相机，AI 智慧旗舰' },
          { name: 'OPPO Find X8 Pro', brand: 'OPPO', categoryId: 3, price: 5999.00, subtitle: '哈苏人像双潜望，天玑旗舰影像' },
          { name: '联想拯救者 Y9000P 2024', brand: '联想', categoryId: 8, price: 9499.00, subtitle: '满血 RTX 4060，电竞性能猛兽' },
          { name: '华为 MateBook X Pro', brand: 'HUAWEI', categoryId: 8, price: 9999.00, subtitle: '3.1K 原色触控屏，轻薄商务旗舰' },
          { name: 'Apple MacBook Air 13 英寸 M3', brand: 'Apple', categoryId: 8, price: 7999.00, subtitle: 'M3 芯片加持，轻薄长续航' },
          { name: 'Apple iPad Pro 11 英寸 M4', brand: 'Apple', categoryId: 9, price: 8999.00, subtitle: '超薄 OLED 屏，M4 强劲性能' },
          { name: '华为 MatePad Pro 13.2', brand: 'HUAWEI', categoryId: 9, price: 5199.00, subtitle: '柔性 OLED 大屏，星闪生产力' },
          { name: 'AOC 27 英寸 2K 显示器 Q27G3S', brand: 'AOC', categoryId: 21, price: 1299.00, subtitle: '2K 165Hz 高刷，电竞小金刚' },
          { name: '戴尔 U2723QE 4K 显示器', brand: '戴尔', categoryId: 21, price: 3899.00, subtitle: '4K IPS Black 屏，专业色准' },
          { name: '华硕 ROG 27 英寸电竞显示器 XG27ACS', brand: '华硕', categoryId: 21, price: 2299.00, subtitle: '180Hz 高刷，Fast IPS 面板' }
        ]
      },
      {
        name: '声影智能专营店',
        description: '耳机音箱智能穿戴，沉浸式影音体验',
        products: [
          { name: '索尼 WH-1000XM5', brand: '索尼', categoryId: 11, price: 2499.00, subtitle: '旗舰级降噪，三十小时长续航' },
          { name: 'Apple AirPods Pro 2', brand: 'Apple', categoryId: 11, price: 1899.00, subtitle: '主动降噪，自适应空间音频' },
          { name: '华为 FreeBuds Pro 4', brand: 'HUAWEI', categoryId: 11, price: 1499.00, subtitle: '双单元降噪，高清无损音质' },
          { name: '小米 Buds 5 Pro', brand: '小米', categoryId: 11, price: 999.00, subtitle: '圈瓷同轴单元，55dB 深度降噪' },
          { name: 'Bose QuietComfort Ultra', brand: 'Bose', categoryId: 11, price: 3199.00, subtitle: '沉浸空间音频，顶级降噪体验' },
          { name: 'JBL Charge 5 音乐金砖 5', brand: 'JBL', categoryId: 12, price: 1299.00, subtitle: '户外防水便携，强劲低音' },
          { name: 'Bose SoundLink Flex', brand: 'Bose', categoryId: 12, price: 1699.00, subtitle: '便携防水音箱，澎湃立体音效' },
          { name: '小米小爱音箱 Pro', brand: '小米', categoryId: 12, price: 299.00, subtitle: '智能语音控制，全屋设备互联' },
          { name: '哈曼卡顿 Aura Studio 4', brand: '哈曼卡顿', categoryId: 12, price: 1999.00, subtitle: '透明水母造型，律动氛围灯效' },
          { name: '漫步者 S1000MKII 书架音箱', brand: '漫步者', categoryId: 12, price: 1199.00, subtitle: 'Hi-Res 金标认证，木质书架音箱' },
          { name: 'Apple Watch Series 9', brand: 'Apple', categoryId: 14, price: 3199.00, subtitle: '健康监测全面，双指互点操作' },
          { name: '华为 Watch GT 5 Pro', brand: 'HUAWEI', categoryId: 14, price: 2499.00, subtitle: '蓝宝石表镜，两周超长续航' }
        ]
      },
      {
        name: '星辰数码生活馆',
        description: '数码生活全场景，精选好物一站购齐',
        products: [
          { name: 'vivo X200 Pro', brand: 'vivo', categoryId: 3, price: 5499.00, subtitle: '蔡司超级长焦，蓝晶旗舰芯片' },
          { name: '三星 Galaxy S24 Ultra', brand: '三星', categoryId: 3, price: 9699.00, subtitle: '2 亿像素影像，内置 S Pen' },
          { name: '华硕天选 5 Pro', brand: '华硕', categoryId: 8, price: 8299.00, subtitle: '锐龙 R9 处理器，高刷电竞屏' },
          { name: '戴尔 XPS 13', brand: '戴尔', categoryId: 8, price: 8999.00, subtitle: '轻薄窄边框，高端商务办公本' },
          { name: '小米平板 6S Pro', brand: '小米', categoryId: 9, price: 3299.00, subtitle: '3K 高刷大屏，澎湃强劲性能' },
          { name: '三星 Galaxy Tab S9', brand: '三星', categoryId: 9, price: 5499.00, subtitle: '二代骁龙 8，S Pen 随手写' },
          { name: '小米 Redmi 显示器 27 英寸 2K', brand: '小米', categoryId: 21, price: 899.00, subtitle: '2K 高刷护眼，办公娱乐兼顾' },
          { name: '小米 Watch S4', brand: '小米', categoryId: 14, price: 999.00, subtitle: '澎湃 OS 系统，全天健康监测' },
          { name: '三星 Galaxy Watch6', brand: '三星', categoryId: 14, price: 1899.00, subtitle: '睡眠健康监测，旋转表圈设计' },
          { name: '小米手环 9', brand: '小米', categoryId: 15, price: 269.00, subtitle: '轻薄大屏显示，二十一天续航' },
          { name: '华为手环 9', brand: 'HUAWEI', categoryId: 15, price: 299.00, subtitle: '睡眠呼吸监测，轻盈舒适佩戴' },
          { name: '荣耀手环 9', brand: '荣耀', categoryId: 15, price: 249.00, subtitle: '1.57 英寸大屏，血氧心率监测' }
        ]
      }
    ]
  },
  {
    topCategoryId: 16,
    topCategoryName: '家用电器',
    stores: [
      {
        name: '居家优选电器旗舰店',
        description: '厨房小家电精选，让烹饪更简单',
        products: [
          { name: '美的 5L 电饭煲 MB-RE517', brand: '美的', categoryId: 18, price: 329.00, subtitle: '一键柴火饭，五升大容量' },
          { name: '苏泊尔 4L 球釜电饭煲 CFXB40FC8353-75', brand: '苏泊尔', categoryId: 18, price: 399.00, subtitle: '球釜内胆，受热更均匀' },
          { name: '九阳 4L 铁釜电饭煲 F-40T5', brand: '九阳', categoryId: 18, price: 449.00, subtitle: '铁釜内胆，米饭香甜软糯' },
          { name: '松下 SR-AC071 电饭煲', brand: '松下', categoryId: 18, price: 899.00, subtitle: '日本原装内胆，智能预约' },
          { name: '美的 5.5L 空气炸锅 KFR-55', brand: '美的', categoryId: 19, price: 269.00, subtitle: '大容量可视窗，少油更健康' },
          { name: '苏泊尔 5L 空气炸锅 KJ50D808', brand: '苏泊尔', categoryId: 19, price: 299.00, subtitle: '五升大容量，一键智能菜单' },
          { name: '九阳 5.5L 空气炸锅 VF516', brand: '九阳', categoryId: 19, price: 329.00, subtitle: '可视炸篮设计，无油低脂' },
          { name: '飞利浦 HD9252 空气炸锅', brand: '飞利浦', categoryId: 19, price: 999.00, subtitle: '专利热风循环，锁住食材水分' },
          { name: '九阳破壁机 L18-P132', brand: '九阳', categoryId: 20, price: 899.00, subtitle: '静音破壁免手洗，一机多用' },
          { name: '美的破壁机 MJ-BL1543A', brand: '美的', categoryId: 20, price: 799.00, subtitle: '八叶精钢刀，细腻破壁无渣' },
          { name: '苏泊尔破壁机 SP902S', brand: '苏泊尔', categoryId: 20, price: 699.00, subtitle: '可拆洗刀座，一键清洗' },
          { name: 'Vitamix 破壁机 5200', brand: 'Vitamix', categoryId: 20, price: 4999.00, subtitle: '美国进口电机，商用级破壁' }
        ]
      },
      {
        name: '品质厨电生活馆',
        description: '品质厨电严选，智能烹饪新体验',
        products: [
          { name: '福库 CRP-HP065SR 电饭煲', brand: '福库', categoryId: 18, price: 1299.00, subtitle: '韩国原装进口，高压快煮' },
          { name: '小米米家电饭煲 4L', brand: '小米', categoryId: 18, price: 249.00, subtitle: '智能预约烹饪，APP 远程控制' },
          { name: '象印 NS-ZCH10HC 电饭煲', brand: '象印', categoryId: 18, price: 1099.00, subtitle: '日本原装内胆，厚釜蓄热' },
          { name: '虎牌 JAX-B10C 电饭煲', brand: '虎牌', categoryId: 18, price: 799.00, subtitle: '日本原装进口，土锅涂层' },
          { name: '小米米家空气炸锅 3.5L', brand: '小米', categoryId: 19, price: 249.00, subtitle: '智能温控，APP 海量食谱' },
          { name: '摩飞 MR8100 空气炸锅', brand: '摩飞', categoryId: 19, price: 499.00, subtitle: '英伦复古外观，双锅可换' },
          { name: '小熊 4.5L 空气炸锅 QZG-C45D1', brand: '小熊', categoryId: 19, price: 199.00, subtitle: '小巧不占地，可视化烹饪' },
          { name: '山本 5L 空气炸锅 6916', brand: '山本', categoryId: 19, price: 209.00, subtitle: '五升大容量，家用多功能' },
          { name: '摩飞榨汁杯 MR9800', brand: '摩飞', categoryId: 20, price: 199.00, subtitle: '便携无线榨汁，随行鲜榨' },
          { name: '小熊料理棒 JBQ-B50T1', brand: '小熊', categoryId: 20, price: 159.00, subtitle: '多功能料理棒，辅食好帮手' },
          { name: '西屋破壁机 WFB-HS0465', brand: '西屋', categoryId: 20, price: 1299.00, subtitle: '美国品牌，静音破壁加热' },
          { name: '松下破壁机 MX-ZX1800', brand: '松下', categoryId: 20, price: 1899.00, subtitle: '日本原装刀头，细腻破壁' }
        ]
      },
      {
        name: '小家电精选专营店',
        description: '实用小家电集合，居家生活好帮手',
        products: [
          { name: '格兰仕 4L 电饭煲 B401T-30', brand: '格兰仕', categoryId: 18, price: 219.00, subtitle: '智能预约，不粘内胆易清洗' },
          { name: '小熊 3L 迷你电饭煲 DFB-B30R1', brand: '小熊', categoryId: 18, price: 169.00, subtitle: '迷你小巧，一人食刚刚好' },
          { name: '东芝 4L 多功能电饭煲 RC-10HPC', brand: '东芝', categoryId: 18, price: 699.00, subtitle: '日本品牌，多功能菜单' },
          { name: '半球 5L 电饭煲 CFXB50-2', brand: '半球', categoryId: 18, price: 139.00, subtitle: '老牌国货，大容量实惠' },
          { name: '利仁 5L 空气炸锅 KZ-5500', brand: '利仁', categoryId: 19, price: 239.00, subtitle: '五升大容量，无油低脂炸' },
          { name: '法格 6L 空气炸锅 AFG-60', brand: '法格', categoryId: 19, price: 459.00, subtitle: '西班牙品牌，六升大容量' },
          { name: '大宇 4L 空气炸锅 K6', brand: '大宇', categoryId: 19, price: 399.00, subtitle: '韩国品牌，复古高颜值' },
          { name: '格兰仕 5L 空气炸锅 KG50Y', brand: '格兰仕', categoryId: 19, price: 229.00, subtitle: '五升大容量，一键智能菜单' },
          { name: '倍科破壁机 KTM 8930', brand: '倍科', categoryId: 20, price: 799.00, subtitle: '欧洲品牌，静音破壁加热' },
          { name: '飞利浦搅拌机 HR3652', brand: '飞利浦', categoryId: 20, price: 499.00, subtitle: '一机多能，五档调速之选' },
          { name: '惠而浦破壁机 WBL-C81E', brand: '惠而浦', categoryId: 20, price: 599.00, subtitle: '美式大功率，细腻破壁' },
          { name: '奥克斯破壁机 HX-PB921', brand: '奥克斯', categoryId: 20, price: 399.00, subtitle: '家用多功能，高性价比' }
        ]
      }
    ]
  },
  {
    topCategoryId: 22,
    topCategoryName: '服饰',
    stores: [
      {
        name: '潮流男装旗舰店',
        description: '潮流男装精选，打造日常穿搭',
        products: [
          { name: '优衣库 男士纯棉圆领T恤', brand: '优衣库', categoryId: 24, price: 99.00, subtitle: '亲肤透气，基础百搭款' },
          { name: '优衣库 男士轻型羽绒服', brand: '优衣库', categoryId: 24, price: 599.00, subtitle: '轻暖便携，可收纳设计' },
          { name: '海澜之家 男士休闲夹克', brand: '海澜之家', categoryId: 24, price: 399.00, subtitle: '商务休闲两相宜，挺括有型' },
          { name: '太平鸟 男士宽松卫衣', brand: '太平鸟', categoryId: 24, price: 299.00, subtitle: '潮流宽松版型，青春活力' },
          { name: '森马 男士牛仔裤', brand: '森马', categoryId: 24, price: 199.00, subtitle: '弹力直筒版型，舒适耐穿' },
          { name: '杰克琼斯 男士修身衬衫', brand: '杰克琼斯', categoryId: 24, price: 349.00, subtitle: '修身剪裁，通勤质感之选' },
          { name: 'GXG 男士商务西装', brand: 'GXG', categoryId: 24, price: 899.00, subtitle: '修身版型，商务正装之选' },
          { name: '罗蒙 男士羊毛大衣', brand: '罗蒙', categoryId: 24, price: 1299.00, subtitle: '羊毛混纺，保暖挺括之选' },
          { name: '七匹狼 男士夹克外套', brand: '七匹狼', categoryId: 24, price: 499.00, subtitle: '防风保暖，经典商务风' },
          { name: '新秀丽 商务双肩包', brand: '新秀丽', categoryId: 28, price: 899.00, subtitle: '商务通勤，笔记本隔层' },
          { name: '威戈 15 英寸电脑背包', brand: '威戈', categoryId: 28, price: 499.00, subtitle: '瑞士品牌，防泼水耐磨' },
          { name: '小米 极简都市双肩包', brand: '小米', categoryId: 28, price: 129.00, subtitle: '简约大容量，轻便通勤' }
        ]
      },
      {
        name: '优雅女装生活馆',
        description: '优雅女装集合，穿出自信气质',
        products: [
          { name: '优衣库 女士摇粒绒外套', brand: '优衣库', categoryId: 25, price: 199.00, subtitle: '柔软保暖，轻便百搭之选' },
          { name: '太平鸟 女士针织连衣裙', brand: '太平鸟', categoryId: 25, price: 459.00, subtitle: '温柔针织材质，显瘦版型' },
          { name: '伊芙丽 女士风衣外套', brand: '伊芙丽', categoryId: 25, price: 899.00, subtitle: '经典翻领风衣，气质通勤' },
          { name: '韩都衣舍 女士宽松毛衣', brand: '韩都衣舍', categoryId: 25, price: 239.00, subtitle: '慵懒宽松版型，柔软亲肤' },
          { name: '乐町 女士百褶半身裙', brand: '乐町', categoryId: 25, price: 269.00, subtitle: '高腰显瘦，灵动百褶之选' },
          { name: '波司登 女士轻薄羽绒服', brand: '波司登', categoryId: 25, price: 899.00, subtitle: '轻薄保暖，时尚修身之选' },
          { name: 'ONLY 女士修身牛仔裤', brand: 'ONLY', categoryId: 25, price: 349.00, subtitle: '修身显瘦，弹力舒适之选' },
          { name: '茵曼 女士棉麻衬衫', brand: '茵曼', categoryId: 25, price: 299.00, subtitle: '棉麻质感，文艺清新之选' },
          { name: '歌莉娅 女士羊毛大衣', brand: '歌莉娅', categoryId: 25, price: 1599.00, subtitle: '羊毛双面呢，优雅气质' },
          { name: '国家地理 双肩摄影包', brand: '国家地理', categoryId: 28, price: 799.00, subtitle: '专业摄影包，多隔层防震' },
          { name: '迪卡侬 徒步双肩包 30L', brand: '迪卡侬', categoryId: 28, price: 199.00, subtitle: '轻量透气，徒步旅行之选' },
          { name: '耐克 运动双肩包', brand: 'Nike', categoryId: 28, price: 299.00, subtitle: '大容量收纳，运动通勤' }
        ]
      },
      {
        name: '运动潮流专营店',
        description: '运动潮流装备，活力每一步',
        products: [
          { name: '耐克 Air Force 1 运动鞋', brand: 'Nike', categoryId: 27, price: 799.00, subtitle: '经典空军一号，百搭板鞋' },
          { name: '阿迪达斯 Ultraboost 22 跑鞋', brand: 'adidas', categoryId: 27, price: 1299.00, subtitle: '爆米花中底，回弹舒适' },
          { name: '安踏 冠军跑鞋 3.0', brand: '安踏', categoryId: 27, price: 499.00, subtitle: '氮科技中底，轻弹缓震' },
          { name: '李宁 飞电 4 碳板跑鞋', brand: '李宁', categoryId: 27, price: 1099.00, subtitle: '全掌碳板，竞速破速之选' },
          { name: '特步 160X 5.0 竞速跑鞋', brand: '特步', categoryId: 27, price: 999.00, subtitle: '全掌碳板，马拉松竞速' },
          { name: '鸿星尔克 芷境 2 跑鞋', brand: '鸿星尔克', categoryId: 27, price: 599.00, subtitle: '高回弹中底，轻盈透气' },
          { name: '彪马 RS-X 复古运动鞋', brand: 'PUMA', categoryId: 27, price: 699.00, subtitle: '复古拼接鞋面，街头潮流' },
          { name: '新百伦 574 复古鞋', brand: 'New Balance', categoryId: 27, price: 649.00, subtitle: '经典复古鞋型，舒适耐穿' },
          { name: "斯凯奇 熊猫鞋 D'Lites", brand: '斯凯奇', categoryId: 27, price: 599.00, subtitle: '厚底显高，轻便舒适之选' },
          { name: '阿迪达斯 经典双肩包', brand: 'adidas', categoryId: 28, price: 259.00, subtitle: '经典三条纹，轻便耐用' },
          { name: '李宁 运动双肩包', brand: '李宁', categoryId: 28, price: 239.00, subtitle: '运动大容量，透气背板' },
          { name: '途明 TUMI 电脑双肩包', brand: 'TUMI', categoryId: 28, price: 3299.00, subtitle: '高端商务，弹道尼龙之选' }
        ]
      }
    ]
  },
  {
    topCategoryId: 29,
    topCategoryName: '美妆个护',
    stores: [
      {
        name: '环球美妆旗舰店',
        description: '国际美妆大牌，正品保障专柜同源',
        products: [
          { name: '兰蔻 小黑瓶面霜 50ml', brand: '兰蔻', categoryId: 31, price: 1080.00, subtitle: '修护屏障，紧致淡纹之选' },
          { name: '雅诗兰黛 多效智妍面霜 75ml', brand: '雅诗兰黛', categoryId: 31, price: 920.00, subtitle: '抗老紧致，滋润不油腻' },
          { name: '海蓝之谜 精华面霜 60ml', brand: '海蓝之谜', categoryId: 31, price: 2680.00, subtitle: '深海修护，滋润焕活之选' },
          { name: '珂润 润浸保湿面霜 40g', brand: '珂润', categoryId: 31, price: 179.00, subtitle: '敏感肌适用，温和保湿' },
          { name: '兰蔻 小黑瓶精华肌底液 50ml', brand: '兰蔻', categoryId: 32, price: 1080.00, subtitle: '强韧肌底，稳定修护之选' },
          { name: '雅诗兰黛 小棕瓶精华 50ml', brand: '雅诗兰黛', categoryId: 32, price: 950.00, subtitle: '夜间修护，改善暗沉之选' },
          { name: '修丽可 紫米精华 30ml', brand: '修丽可', categoryId: 32, price: 780.00, subtitle: '紧致饱满，弹润透亮之选' },
          { name: '欧莱雅 黑精华 50ml', brand: '欧莱雅', categoryId: 32, price: 349.00, subtitle: '抗初老，强韧修护之选' },
          { name: '迪奥 烈艳蓝金口红 999', brand: '迪奥', categoryId: 34, price: 350.00, subtitle: '经典正红色，高级显白' },
          { name: '香奈儿 炫亮魅力唇膏 58', brand: '香奈儿', categoryId: 34, price: 380.00, subtitle: '丝绒质地，优雅显色之选' },
          { name: '圣罗兰 小金条口红 21', brand: '圣罗兰', categoryId: 34, price: 360.00, subtitle: '丝滑哑光，高级显白之选' },
          { name: '阿玛尼 红管唇釉 405', brand: '阿玛尼', categoryId: 34, price: 330.00, subtitle: '烂番茄色，丝绒显色之选' }
        ]
      },
      {
        name: '护肤专营店',
        description: '专注护肤精选，呵护每一寸肌肤',
        products: [
          { name: '玉兰油 大红瓶面霜 50g', brand: '玉兰油', categoryId: 31, price: 269.00, subtitle: '烟酰胺抗老，紧致弹润' },
          { name: '百雀羚 水嫩倍现面霜 50g', brand: '百雀羚', categoryId: 31, price: 129.00, subtitle: '草本保湿，温和滋养之选' },
          { name: '薇诺娜 舒敏保湿特护霜 50g', brand: '薇诺娜', categoryId: 31, price: 268.00, subtitle: '敏感肌修护，舒缓保湿' },
          { name: '科颜氏 高保湿面霜 50ml', brand: '科颜氏', categoryId: 31, price: 319.00, subtitle: '冰川保护蛋白，长效保湿' },
          { name: '资生堂 百优精纯面霜 50ml', brand: '资生堂', categoryId: 31, price: 680.00, subtitle: '抗老紧致，弹润滋养之选' },
          { name: '珀莱雅 双抗精华 30ml', brand: '珀莱雅', categoryId: 32, price: 269.00, subtitle: '抗氧抗糖，提亮肤色之选' },
          { name: '自然堂 雪域精粹精华 40ml', brand: '自然堂', categoryId: 32, price: 219.00, subtitle: '雪域植萃，补水保湿之选' },
          { name: '资生堂 红腰子精华 50ml', brand: '资生堂', categoryId: 32, price: 899.00, subtitle: '强韧肌底，稳定修护之选' },
          { name: 'SK-II 神仙水精华 230ml', brand: 'SK-II', categoryId: 32, price: 1540.00, subtitle: '核心成分 PITERA，调理肤质' },
          { name: '赫莲娜 绿宝瓶精华 50ml', brand: '赫莲娜', categoryId: 32, price: 1790.00, subtitle: '修护屏障，抗氧紧致之选' },
          { name: '雅诗兰黛 DW 粉底液 30ml', brand: '雅诗兰黛', categoryId: 35, price: 430.00, subtitle: '持妆控油，遮瑕自然之选' },
          { name: '兰蔻 菁纯粉底液 30ml', brand: '兰蔻', categoryId: 35, price: 950.00, subtitle: '养肤粉底，滋润奶油肌' }
        ]
      },
      {
        name: '彩妆生活馆',
        description: '彩妆好物集合，轻松玩转妆容',
        products: [
          { name: '魅可 子弹头口红 Chili', brand: '魅可', categoryId: 34, price: 190.00, subtitle: '经典小辣椒色，雾面显白' },
          { name: '花西子 同心锁口红', brand: '花西子', categoryId: 34, price: 259.00, subtitle: '东方雕花，国风彩妆之选' },
          { name: '完美日记 小细跟口红', brand: '完美日记', categoryId: 34, price: 89.00, subtitle: '丝绒哑光，显色持久之选' },
          { name: '珂拉琪 空气唇釉', brand: '珂拉琪', categoryId: 34, price: 69.00, subtitle: '轻薄不沾杯，雾面显色' },
          { name: '纪梵希 小羊皮口红 306', brand: '纪梵希', categoryId: 34, price: 395.00, subtitle: '法式小羊皮，滋润显色' },
          { name: '阿玛尼 权力粉底液 30ml', brand: '阿玛尼', categoryId: 35, price: 630.00, subtitle: '高遮瑕持妆，哑光妆效' },
          { name: '圣罗兰 超模粉底液 25ml', brand: '圣罗兰', categoryId: 35, price: 590.00, subtitle: '轻薄贴肤，自然光泽之选' },
          { name: '玫珂菲 高清粉底液 30ml', brand: '玫珂菲', categoryId: 35, price: 420.00, subtitle: '高清遮瑕，持妆不脱之选' },
          { name: '植村秀 小方瓶粉底液 30ml', brand: '植村秀', categoryId: 35, price: 460.00, subtitle: '日系轻薄，自然裸妆之选' },
          { name: '欧莱雅 吸油棒粉底液 30ml', brand: '欧莱雅', categoryId: 35, price: 219.00, subtitle: '控油哑光，持妆遮瑕之选' },
          { name: '卡姿兰 小夜猫粉底液 30ml', brand: '卡姿兰', categoryId: 35, price: 139.00, subtitle: '持妆控油，遮瑕水润之选' },
          { name: '毛戈平 光感滋润粉底液 30ml', brand: '毛戈平', categoryId: 35, price: 390.00, subtitle: '专业底妆，光感滋润之选' }
        ]
      }
    ]
  },
  {
    topCategoryId: 36,
    topCategoryName: '食品生鲜',
    stores: [
      {
        name: '零食优选旗舰店',
        description: '休闲零食精选，追剧办公好伴侣',
        products: [
          { name: '三只松鼠 每日坚果 750g', brand: '三只松鼠', categoryId: 38, price: 129.00, subtitle: '混合坚果，每日一包之选' },
          { name: '良品铺子 混合坚果 750g', brand: '良品铺子', categoryId: 38, price: 139.00, subtitle: '七种坚果，营养均衡之选' },
          { name: '百草味 每日坚果 750g', brand: '百草味', categoryId: 38, price: 119.00, subtitle: '科学配比，新鲜锁鲜之选' },
          { name: '洽洽 小黄袋每日坚果 780g', brand: '洽洽', categoryId: 38, price: 129.00, subtitle: '关键保鲜技术，坚果新鲜' },
          { name: '沃隆 每日坚果 750g', brand: '沃隆', categoryId: 38, price: 149.00, subtitle: '六种坚果，独立小包装' },
          { name: '奥利奥 夹心饼干 原味 466g', brand: '奥利奥', categoryId: 39, price: 29.90, subtitle: '经典原味，扭一扭泡一泡' },
          { name: '达利园 法式小面包 1kg', brand: '达利园', categoryId: 39, price: 39.90, subtitle: '松软香甜，早餐好搭档' },
          { name: '盼盼 手撕面包 1kg', brand: '盼盼', categoryId: 39, price: 32.90, subtitle: '手撕松软，奶香浓郁之选' },
          { name: '好丽友 派 巧克力味 12 枚', brand: '好丽友', categoryId: 39, price: 29.90, subtitle: '巧克力涂层，松软夹心' },
          { name: '趣多多 曲奇饼干 454g', brand: '趣多多', categoryId: 39, price: 25.90, subtitle: '巧克力豆，酥脆可口之选' },
          { name: '金龙鱼 五常大米 5kg', brand: '金龙鱼', categoryId: 41, price: 69.90, subtitle: '五常产区，米香浓郁之选' },
          { name: '福临门 秋田小町大米 5kg', brand: '福临门', categoryId: 41, price: 59.90, subtitle: '东北好米，颗粒饱满之选' }
        ]
      },
      {
        name: '粮油生鲜专营店',
        description: '粮油米面生鲜，厨房必备好物',
        products: [
          { name: '稻香村 京八件糕点礼盒', brand: '稻香村', categoryId: 39, price: 128.00, subtitle: '传统京味，节日礼盒之选' },
          { name: '徐福记 沙琪玛 1kg', brand: '徐福记', categoryId: 39, price: 39.90, subtitle: '松软香甜，经典零食之选' },
          { name: '康师傅 3+2 饼干 500g', brand: '康师傅', categoryId: 39, price: 19.90, subtitle: '酥脆夹心，经典口味之选' },
          { name: '桃李 醇熟吐司面包 400g', brand: '桃李', categoryId: 39, price: 15.90, subtitle: '醇熟工艺，松软可口之选' },
          { name: '北大荒 五常稻花香大米 10kg', brand: '北大荒', categoryId: 41, price: 129.00, subtitle: '五常稻花香，颗粒饱满' },
          { name: '十月稻田 稻花香大米 5kg', brand: '十月稻田', categoryId: 41, price: 59.90, subtitle: '东北稻花香，米香四溢' },
          { name: '乔府大院 五常大米 5kg', brand: '乔府大院', categoryId: 41, price: 69.90, subtitle: '五常核心产区，软糯香甜' },
          { name: '香满园 东北大米 5kg', brand: '香满园', categoryId: 41, price: 49.90, subtitle: '东北优质大米，粒粒饱满' },
          { name: '柴火大院 五常大米 5kg', brand: '柴火大院', categoryId: 41, price: 79.90, subtitle: '五常稻花香，原产地直供' },
          { name: '苏垦 南粳 46 大米 5kg', brand: '苏垦', categoryId: 41, price: 59.90, subtitle: '江苏优质粳米，软糯清香' },
          { name: '太粮 靓虾王香米 5kg', brand: '太粮', categoryId: 41, price: 55.90, subtitle: '丝苗香米，饭香浓郁之选' },
          { name: '佳沛 阳光金果奇异果 12 粒', brand: '佳沛', categoryId: 42, price: 89.90, subtitle: '新西兰进口，酸甜多汁' }
        ]
      },
      {
        name: '鲜果时光生活馆',
        description: '当季鲜果直采，新鲜甜到心里',
        products: [
          { name: '来伊份 每日坚果 750g', brand: '来伊份', categoryId: 38, price: 135.00, subtitle: '混合坚果，新鲜锁鲜之选' },
          { name: '姚生记 碧根果 500g', brand: '姚生记', categoryId: 38, price: 69.00, subtitle: '奶香碧根果，颗颗饱满' },
          { name: '恒康 巴旦木 500g', brand: '恒康', categoryId: 38, price: 59.00, subtitle: '原味巴旦木，香脆可口' },
          { name: '甘源 蟹黄味瓜子仁 500g', brand: '甘源', categoryId: 38, price: 39.00, subtitle: '蟹黄风味，酥脆入味之选' },
          { name: '农夫山泉 17.5° 鲜橙 5kg', brand: '农夫山泉', categoryId: 42, price: 69.90, subtitle: '鲜甜多汁，产地直采之选' },
          { name: '褚橙 冰糖橙礼盒 5kg', brand: '褚橙', categoryId: 42, price: 99.00, subtitle: '云南冰糖橙，清甜化渣' },
          { name: '都乐 菲律宾香蕉 1kg', brand: '都乐', categoryId: 42, price: 19.90, subtitle: '香甜软糯，营养早餐之选' },
          { name: '怡颗莓 秘鲁蓝莓 125g×4', brand: '怡颗莓', categoryId: 42, price: 59.90, subtitle: '进口蓝莓，酸甜饱满之选' },
          { name: '百果园 智利车厘子 2kg', brand: '百果园', categoryId: 42, price: 129.00, subtitle: '智利进口，果大味甜之选' },
          { name: '洪九果品 泰国金枕榴莲 1 个', brand: '洪九果品', categoryId: 42, price: 159.00, subtitle: '泰国金枕，软糯香甜之选' },
          { name: '疆果果 新疆阿克苏苹果 5kg', brand: '疆果果', categoryId: 42, price: 59.90, subtitle: '冰糖心苹果，脆甜多汁' },
          { name: '果琳 海南贵妃芒 5kg', brand: '果琳', categoryId: 42, price: 49.90, subtitle: '海南贵妃芒，香甜细腻' }
        ]
      }
    ]
  },
  {
    topCategoryId: 43,
    topCategoryName: '家居生活',
    stores: [
      {
        name: '家居生活旗舰店',
        description: '家居生活好物，提升居家幸福感',
        products: [
          { name: '水星家纺 60 支长绒棉四件套', brand: '水星家纺', categoryId: 45, price: 599.00, subtitle: '六十支长绒棉，亲肤柔软' },
          { name: '罗莱家纺 全棉四件套', brand: '罗莱', categoryId: 45, price: 699.00, subtitle: '全棉面料，舒适透气之选' },
          { name: '富安娜 60 支纯棉四件套', brand: '富安娜', categoryId: 45, price: 799.00, subtitle: '六十支纯棉，细腻亲肤' },
          { name: '梦洁家纺 磨毛四件套', brand: '梦洁', categoryId: 45, price: 499.00, subtitle: '磨毛工艺，秋冬保暖之选' },
          { name: '博洋家纺 水洗棉四件套', brand: '博洋', categoryId: 45, price: 399.00, subtitle: '水洗棉材质，柔软亲肤' },
          { name: '邓禄普 天然乳胶枕', brand: '邓禄普', categoryId: 46, price: 499.00, subtitle: '天然乳胶，护颈透气之选' },
          { name: '睡眠博士 记忆棉枕', brand: '睡眠博士', categoryId: 46, price: 199.00, subtitle: '慢回弹记忆棉，护颈助眠' },
          { name: '诺伊曼 乳胶枕', brand: '诺伊曼', categoryId: 46, price: 299.00, subtitle: '泰国乳胶，透气回弹之选' },
          { name: '富安娜 慢回弹记忆枕', brand: '富安娜', categoryId: 46, price: 259.00, subtitle: '慢回弹记忆棉，贴合颈椎' },
          { name: '水星家纺 决明子枕头', brand: '水星家纺', categoryId: 46, price: 159.00, subtitle: '决明子填充，护颈安睡' },
          { name: '苏泊尔 不粘炒锅 32cm', brand: '苏泊尔', categoryId: 48, price: 299.00, subtitle: '不粘涂层，少油易清洗' },
          { name: '炊大皇 无涂层铁锅 32cm', brand: '炊大皇', categoryId: 48, price: 199.00, subtitle: '无涂层铁锅，补铁健康' }
        ]
      },
      {
        name: '家纺睡眠生活馆',
        description: '家纺床品精选，守护一夜好眠',
        products: [
          { name: '南极人 全棉四件套', brand: '南极人', categoryId: 45, price: 199.00, subtitle: '全棉面料，实惠耐用之选' },
          { name: '恒源祥 纯棉四件套', brand: '恒源祥', categoryId: 45, price: 359.00, subtitle: '纯棉亲肤，经典百搭之选' },
          { name: '无印良品 水洗棉被套四件套', brand: '无印良品', categoryId: 45, price: 699.00, subtitle: '水洗棉质感，简约自然' },
          { name: '雅鹿 抗菌四件套', brand: '雅鹿', categoryId: 45, price: 299.00, subtitle: '抗菌面料，亲肤舒适之选' },
          { name: '罗莱 荞麦枕', brand: '罗莱', categoryId: 46, price: 199.00, subtitle: '荞麦壳填充，透气护颈' },
          { name: '泰普尔 记忆棉枕', brand: '泰普尔', categoryId: 46, price: 1299.00, subtitle: '太空记忆棉，贴合颈椎' },
          { name: '8H 小米乳胶枕', brand: '8H', categoryId: 46, price: 249.00, subtitle: '天然乳胶，透气舒睡之选' },
          { name: '南极人 羽丝绒枕芯', brand: '南极人', categoryId: 46, price: 79.00, subtitle: '羽丝绒填充，柔软蓬松' },
          { name: '景德镇 青花瓷餐具套装 56 件', brand: '景德镇', categoryId: 49, price: 899.00, subtitle: '景德镇青花瓷，中式雅致' },
          { name: '华光陶瓷 骨瓷餐具 56 件', brand: '华光', categoryId: 49, price: 1288.00, subtitle: '骨瓷材质，轻薄透亮之选' },
          { name: '康宁 玻璃餐具套装 10 件', brand: '康宁', categoryId: 49, price: 399.00, subtitle: '耐热玻璃，通透耐用之选' },
          { name: '双立人 刀具砧板套装', brand: '双立人', categoryId: 49, price: 999.00, subtitle: '德国不锈钢，锋利好用' }
        ]
      },
      {
        name: '厨房用品专营店',
        description: '厨房锅具餐具，烹饪得心应手',
        products: [
          { name: '爱仕达 不粘炒锅 30cm', brand: '爱仕达', categoryId: 48, price: 259.00, subtitle: '不粘涂层，少油健康之选' },
          { name: '双立人 不锈钢炒锅 30cm', brand: '双立人', categoryId: 48, price: 899.00, subtitle: '德国不锈钢，导热均匀' },
          { name: '美的 麦饭石不粘锅 32cm', brand: '美的', categoryId: 48, price: 159.00, subtitle: '麦饭石涂层，不粘易洁' },
          { name: '九阳 铁锅 32cm', brand: '九阳', categoryId: 48, price: 179.00, subtitle: '精铁锅身，导热迅速之选' },
          { name: '康巴赫 蜂窝不粘锅 32cm', brand: '康巴赫', categoryId: 48, price: 399.00, subtitle: '蜂窝纹理，耐磨不粘之选' },
          { name: '菲仕乐 不锈钢炒锅 30cm', brand: '菲仕乐', categoryId: 48, price: 1599.00, subtitle: '德国品牌，不锈钢无涂层' },
          { name: '卡赛尔 麦饭石炒锅 30cm', brand: '卡赛尔', categoryId: 48, price: 229.00, subtitle: '麦饭石不粘，轻油少烟' },
          { name: '摩登主妇 北欧餐具套装 16 件', brand: '摩登主妇', categoryId: 49, price: 199.00, subtitle: '北欧风格，简约餐具之选' },
          { name: '川岛屋 日式餐具套装 12 件', brand: '川岛屋', categoryId: 49, price: 169.00, subtitle: '日式手作，质朴温润之选' },
          { name: '瓷魂 中式餐具套装 28 件', brand: '瓷魂', categoryId: 49, price: 299.00, subtitle: '中式青花，家宴好物之选' },
          { name: '苏泊尔 不锈钢餐具套装', brand: '苏泊尔', categoryId: 49, price: 259.00, subtitle: '不锈钢材质，耐用易洗' },
          { name: '顺祥 陶瓷餐具套装 32 件', brand: '顺祥', categoryId: 49, price: 369.00, subtitle: '陶瓷釉面，健康环保之选' }
        ]
      }
    ]
  },
  {
    topCategoryId: 50,
    topCategoryName: '运动户外',
    stores: [
      {
        name: '运动健身旗舰店',
        description: '健身器材精选，居家也能高效训练',
        products: [
          { name: 'lululemon The Mat 瑜伽垫 5mm', brand: 'lululemon', categoryId: 52, price: 680.00, subtitle: '天然橡胶防滑，专业瑜伽' },
          { name: 'Keep 初学者加厚瑜伽垫 10mm', brand: 'Keep', categoryId: 52, price: 139.00, subtitle: '加厚防滑，初学友好之选' },
          { name: '迪卡侬 防滑瑜伽垫 8mm', brand: '迪卡侬', categoryId: 52, price: 99.00, subtitle: '双面防滑，轻便易携之选' },
          { name: '李宁 双面防滑瑜伽垫', brand: '李宁', categoryId: 52, price: 119.00, subtitle: '双面纹理，防滑耐磨之选' },
          { name: '海德 可调节哑铃 20kg', brand: '海德', categoryId: 53, price: 599.00, subtitle: '可调重量，家用省空间' },
          { name: '迪卡侬 包胶哑铃 10kg', brand: '迪卡侬', categoryId: 53, price: 199.00, subtitle: '包胶防滑，安全静音之选' },
          { name: '李宁 六角哑铃 15kg', brand: '李宁', categoryId: 53, price: 299.00, subtitle: '六角防滚，握感舒适之选' },
          { name: 'Keep 可调节哑铃 24kg', brand: 'Keep', categoryId: 53, price: 699.00, subtitle: '快调重量，家庭健身之选' },
          { name: '舒华 家用哑铃套装 20kg', brand: '舒华', categoryId: 53, price: 499.00, subtitle: '家用套装，专业健身之选' },
          { name: '锐步 软壶铃哑铃 12kg', brand: '锐步', categoryId: 53, price: 259.00, subtitle: '软壶铃设计，安全训练' },
          { name: '马西 浸塑哑铃 10kg', brand: '马西', categoryId: 53, price: 169.00, subtitle: '浸塑包胶，防滑耐磨之选' },
          { name: '康乐佳 包胶哑铃 20kg', brand: '康乐佳', categoryId: 53, price: 399.00, subtitle: '包胶哑铃，静音防滑之选' }
        ]
      },
      {
        name: '户外装备专营店',
        description: '专业户外装备，陪你探索山野',
        products: [
          { name: '牧高笛 冷山 3 帐篷', brand: '牧高笛', categoryId: 55, price: 699.00, subtitle: '三季双人帐，防风防雨' },
          { name: '挪客 云尚 2 帐篷', brand: '挪客', categoryId: 55, price: 899.00, subtitle: '轻量化设计，快速搭建' },
          { name: '探路者 自动帐篷 3-4 人', brand: '探路者', categoryId: 55, price: 599.00, subtitle: '全自动速开，防雨防晒' },
          { name: '迪卡侬 快开帐篷 2 人', brand: '迪卡侬', categoryId: 55, price: 399.00, subtitle: '快开设计，便携易收纳' },
          { name: '骆驼 户外帐篷 3-4 人', brand: '骆驼', categoryId: 55, price: 299.00, subtitle: '大空间防雨，户外露营' },
          { name: '黑鹿 轻量化帐篷 2 人', brand: '黑鹿', categoryId: 55, price: 699.00, subtitle: '超轻便携，徒步露营之选' },
          { name: '凯乐石 高山帐篷 2 人', brand: '凯乐石', categoryId: 55, price: 1599.00, subtitle: '专业高山帐，抗风防雪' },
          { name: '北山狼 全自动帐篷 3 人', brand: '北山狼', categoryId: 55, price: 259.00, subtitle: '全自动速开，防晒防雨' },
          { name: '原始人 户外帐篷 3-4 人', brand: '原始人', categoryId: 55, price: 329.00, subtitle: '大空间露营，防雨透气' },
          { name: '哥伦比亚 防水登山鞋', brand: '哥伦比亚', categoryId: 56, price: 899.00, subtitle: '防水透气，抓地耐磨之选' },
          { name: '北面 徒步登山鞋', brand: '北面', categoryId: 56, price: 1099.00, subtitle: '专业徒步，防滑缓震之选' },
          { name: '狼爪 户外登山鞋', brand: '狼爪', categoryId: 56, price: 799.00, subtitle: '德国品牌，防水耐磨之选' }
        ]
      },
      {
        name: '瑜伽生活馆',
        description: '瑜伽运动好物，舒展身心每一刻',
        products: [
          { name: '奥义 天然橡胶瑜伽垫 5mm', brand: '奥义', categoryId: 52, price: 259.00, subtitle: '天然橡胶，防滑回弹之选' },
          { name: '哈他 加宽防滑瑜伽垫', brand: '哈他', categoryId: 52, price: 299.00, subtitle: '加宽设计，防滑舒适之选' },
          { name: '悦步 初学瑜伽垫 10mm', brand: '悦步', categoryId: 52, price: 89.00, subtitle: '加厚缓冲，初学适用之选' },
          { name: '远阳 环保瑜伽垫 6mm', brand: '远阳', categoryId: 52, price: 109.00, subtitle: '环保材质，防滑耐用之选' },
          { name: '途斯博 专业瑜伽垫 5mm', brand: '途斯博', categoryId: 52, price: 189.00, subtitle: '专业防滑，回弹舒适之选' },
          { name: '汇祥 可调哑铃 30kg', brand: '汇祥', categoryId: 53, price: 899.00, subtitle: '大重量可调，专业训练' },
          { name: '探路者 防滑登山鞋', brand: '探路者', categoryId: 56, price: 499.00, subtitle: '防滑耐磨，户外徒步之选' },
          { name: '凯乐石 徒步登山鞋', brand: '凯乐石', categoryId: 56, price: 699.00, subtitle: '专业徒步，防水透气之选' },
          { name: '迪卡侬 轻便登山鞋', brand: '迪卡侬', categoryId: 56, price: 299.00, subtitle: '轻便透气，入门徒步之选' },
          { name: '骆驼 真皮登山鞋', brand: '骆驼', categoryId: 56, price: 359.00, subtitle: '真皮材质，防滑耐磨之选' },
          { name: '萨洛蒙 越野跑鞋 XA Pro 3D', brand: '萨洛蒙', categoryId: 56, price: 1099.00, subtitle: '越野防滑，稳定支撑之选' },
          { name: '始祖鸟 徒步鞋 Aerios', brand: '始祖鸟', categoryId: 56, price: 1599.00, subtitle: '轻量徒步，专业防水之选' }
        ]
      }
    ]
  },
  {
    topCategoryId: 57,
    topCategoryName: '母婴玩具',
    stores: [
      {
        name: '母婴旗舰店',
        description: '母婴用品精选，给宝宝温柔呵护',
        products: [
          { name: '巴拉巴拉 婴儿纯棉连体衣', brand: '巴拉巴拉', categoryId: 59, price: 89.00, subtitle: '纯棉亲肤，宝宝舒适之选' },
          { name: '全棉时代 新生儿连体衣', brand: '全棉时代', categoryId: 59, price: 129.00, subtitle: '全棉材质，柔软透气之选' },
          { name: '好孩子 婴儿长袖连体衣', brand: '好孩子', categoryId: 59, price: 79.00, subtitle: '长袖保暖，活动自如之选' },
          { name: '英氏 婴儿纯棉哈衣', brand: '英氏', categoryId: 59, price: 99.00, subtitle: '纯棉哈衣，贴身舒适之选' },
          { name: '童泰 新生儿连体衣', brand: '童泰', categoryId: 59, price: 59.00, subtitle: '新生儿专用，柔软亲肤' },
          { name: '戴维贝拉 婴儿夹棉连体衣', brand: '戴维贝拉', categoryId: 59, price: 139.00, subtitle: '夹棉保暖，秋冬必备之选' },
          { name: '贝亲 宽口径玻璃奶瓶 240ml', brand: '贝亲', categoryId: 60, price: 129.00, subtitle: '宽口径易清洗，耐高温' },
          { name: '新安怡 自然玻璃奶瓶 240ml', brand: '新安怡', categoryId: 60, price: 159.00, subtitle: '自然吮吸，防胀气之选' },
          { name: '布朗博士 防胀气奶瓶 270ml', brand: '布朗博士', categoryId: 60, price: 139.00, subtitle: '导气管防胀气，宝宝安心' },
          { name: '可么多么 硅胶奶瓶 250ml', brand: '可么多么', categoryId: 60, price: 149.00, subtitle: '全硅胶材质，仿真母乳' },
          { name: '汤美星 防胀气奶瓶 260ml', brand: '汤美星', categoryId: 60, price: 99.00, subtitle: '防胀气设计，英国品牌' },
          { name: 'hegen 奶瓶 240ml', brand: 'hegen', categoryId: 60, price: 219.00, subtitle: '新加坡品牌，方口易清洗' }
        ]
      },
      {
        name: '玩具优选专营店',
        description: '益智玩具集合，陪伴快乐成长',
        products: [
          { name: '乐高 城市系列 消防局 60375', brand: '乐高', categoryId: 62, price: 399.00, subtitle: '城市消防主题，益智拼搭' },
          { name: '乐高 得宝系列 创意箱 10913', brand: '乐高', categoryId: 62, price: 299.00, subtitle: '大颗粒积木，幼儿启蒙' },
          { name: '布鲁可 大颗粒积木 110 粒', brand: '布鲁可', categoryId: 62, price: 199.00, subtitle: '大颗粒易拼搭，益智启蒙' },
          { name: '森宝 军事积木 运输车', brand: '森宝', categoryId: 62, price: 129.00, subtitle: '军事主题积木，细节还原' },
          { name: '启蒙 小颗粒积木 城市系列', brand: '启蒙', categoryId: 62, price: 89.00, subtitle: '小颗粒拼搭，锻炼动手' },
          { name: '邦宝 益智积木 1000 粒', brand: '邦宝', categoryId: 62, price: 159.00, subtitle: '千粒大容量，创意无限' },
          { name: '万代 高达模型 强袭自由', brand: '万代', categoryId: 62, price: 299.00, subtitle: '日本正版，高可动模型' },
          { name: '费乐 磁力片积木 100 片', brand: '费乐', categoryId: 62, price: 239.00, subtitle: '磁力拼搭，益智好玩之选' },
          { name: '奥迪双钻 超级飞侠积木', brand: '奥迪双钻', categoryId: 62, price: 119.00, subtitle: '超级飞侠IP，趣味拼搭' },
          { name: 'Jellycat 邦尼兔 中号', brand: 'Jellycat', categoryId: 63, price: 399.00, subtitle: '英国品牌，柔软安抚之选' },
          { name: '迪士尼 米奇毛绒公仔', brand: '迪士尼', categoryId: 63, price: 129.00, subtitle: '正版米奇，柔软亲肤之选' },
          { name: '泡泡玛特 MOLLY 毛绒公仔', brand: '泡泡玛特', categoryId: 63, price: 199.00, subtitle: 'MOLLY IP，潮流收藏' }
        ]
      },
      {
        name: '婴童生活馆',
        description: '婴童生活用品，妈妈放心之选',
        products: [
          { name: '衣拉拉 宝宝纯棉连体衣', brand: '衣拉拉', categoryId: 59, price: 69.00, subtitle: '纯棉面料，宝宝舒适之选' },
          { name: '米乐熊 婴儿连体衣', brand: '米乐熊', categoryId: 59, price: 49.00, subtitle: '柔软亲肤，实惠好穿之选' },
          { name: '贝贝怡 婴儿长袖连体衣', brand: '贝贝怡', categoryId: 59, price: 59.00, subtitle: '长袖设计，贴身保暖之选' },
          { name: '世喜 断奶神器奶瓶 240ml', brand: '世喜', categoryId: 60, price: 129.00, subtitle: '仿真母乳，断奶好帮手' },
          { name: 'b.box 重力球奶瓶 240ml', brand: 'b.box', categoryId: 60, price: 109.00, subtitle: '重力球设计，宝宝自主喝' },
          { name: 'NUK 宽口玻璃奶瓶 240ml', brand: 'NUK', categoryId: 60, price: 109.00, subtitle: '德国品牌，仿真奶嘴之选' },
          { name: '名创优品 草莓熊毛绒玩具', brand: '名创优品', categoryId: 63, price: 69.00, subtitle: '草莓熊IP，软萌可爱' },
          { name: '巴布豆 小熊毛绒公仔', brand: '巴布豆', categoryId: 63, price: 59.00, subtitle: '柔软亲肤，陪伴入眠之选' },
          { name: '邦尼兔 安抚毛绒兔', brand: '邦尼兔', categoryId: 63, price: 89.00, subtitle: '安抚玩偶，柔软舒适之选' },
          { name: '泰迪熊 经典毛绒熊 60cm', brand: '泰迪熊', categoryId: 63, price: 159.00, subtitle: '经典泰迪熊，大号抱枕' },
          { name: '澳捷尔 泰迪熊公仔', brand: '澳捷尔', categoryId: 63, price: 79.00, subtitle: '柔软毛绒，可爱陪伴之选' },
          { name: '灵动创想 皮卡丘毛绒玩偶', brand: '灵动创想', categoryId: 63, price: 99.00, subtitle: '皮卡丘IP，正版毛绒' }
        ]
      }
    ]
  },
  {
    topCategoryId: 64,
    topCategoryName: '图书文具',
    stores: [
      {
        name: '新华书店旗舰店',
        description: '正版图书直营，好书一站购齐',
        products: [
          { name: '《活着》余华', brand: '作家出版社', categoryId: 66, price: 28.00, subtitle: '余华经典，生命的力量' },
          { name: '《百年孤独》加西亚·马尔克斯', brand: '南海出版公司', categoryId: 66, price: 55.00, subtitle: '魔幻现实主义文学经典' },
          { name: '《平凡的世界》路遥', brand: '北京十月文艺出版社', categoryId: 66, price: 108.00, subtitle: '茅盾文学奖，奋斗史诗' },
          { name: '《三体》刘慈欣', brand: '重庆出版社', categoryId: 66, price: 93.00, subtitle: '雨果奖科幻巨作经典必读' },
          { name: '《白夜行》东野圭吾', brand: '南海出版公司', categoryId: 66, price: 39.50, subtitle: '东野圭吾悬疑经典之选' },
          { name: '《围城》钱钟书', brand: '人民文学出版社', categoryId: 66, price: 39.00, subtitle: '现代文学讽刺经典之选' },
          { name: '《窗边的小豆豆》黑柳彻子', brand: '南海出版公司', categoryId: 67, price: 39.50, subtitle: '温暖童心的成长故事之选' },
          { name: '《小王子》圣埃克苏佩里', brand: '人民文学出版社', categoryId: 67, price: 25.00, subtitle: '写给大人的童话经典必读' },
          { name: '《夏洛的网》E.B.怀特', brand: '上海译文出版社', categoryId: 67, price: 26.00, subtitle: '关于友谊与生命的童话' },
          { name: '国誉 Campus 笔记本 A5', brand: '国誉', categoryId: 70, price: 12.90, subtitle: '日本文具，顺滑书写之选' },
          { name: '无印良品 周计划本 A5', brand: '无印良品', categoryId: 70, price: 19.00, subtitle: '简约排版，高效规划之选' },
          { name: '得力 皮面笔记本 A5', brand: '得力', categoryId: 70, price: 29.90, subtitle: '皮面质感，商务记录之选' }
        ]
      },
      {
        name: '少儿阅读专营店',
        description: '少儿读物精选，点亮阅读童年',
        products: [
          { name: '《草房子》曹文轩', brand: '江苏凤凰少年儿童出版社', categoryId: 67, price: 25.00, subtitle: '纯美小说，童年记忆之选' },
          { name: '《神奇校车》乔安娜·柯尔', brand: '贵州人民出版社', categoryId: 67, price: 138.00, subtitle: '科普绘本，探索科学之选' },
          { name: '《哈利·波特与魔法石》J.K.罗琳', brand: '人民文学出版社', categoryId: 67, price: 69.00, subtitle: '魔法世界，奇幻冒险之选' },
          { name: '《不一样的卡梅拉》克利斯提昂·约里波瓦', brand: '二十一世纪出版社', categoryId: 67, price: 120.00, subtitle: '经典绘本，勇敢冒险之选' },
          { name: '《DK 博物大百科》英国 DK 公司', brand: '科学普及出版社', categoryId: 67, price: 298.00, subtitle: '高清图鉴，博物百科之选' },
          { name: '《米小圈上学记》北猫', brand: '四川少年儿童出版社', categoryId: 67, price: 100.00, subtitle: '校园趣事，快乐阅读之选' },
          { name: '《尘埃落定》阿来', brand: '人民文学出版社', categoryId: 66, price: 45.00, subtitle: '茅盾文学奖，藏地史诗' },
          { name: '《明朝那些事儿》当年明月', brand: '北京联合出版公司', categoryId: 66, price: 358.00, subtitle: '幽默讲述明朝历史之选' },
          { name: '《局外人》阿尔贝·加缪', brand: '上海译文出版社', categoryId: 66, price: 32.00, subtitle: '存在主义文学经典之选' },
          { name: '百乐 中性笔 P500 0.5mm', brand: '百乐', categoryId: 69, price: 8.90, subtitle: '日本品牌，顺滑速干之选' },
          { name: '斑马 中性笔 JJ15 0.5mm', brand: '斑马', categoryId: 69, price: 6.50, subtitle: '顺滑书写，按动设计之选' },
          { name: '派通 中性笔 EnerGel 0.5mm', brand: '派通', categoryId: 69, price: 9.90, subtitle: '速干墨水，书写顺滑之选' }
        ]
      },
      {
        name: '文具优选生活馆',
        description: '书写文具好物，记录每个灵感',
        products: [
          { name: '三菱 中性笔 UB-150 0.5mm', brand: '三菱', categoryId: 69, price: 7.50, subtitle: '日本品牌，顺滑耐用之选' },
          { name: '晨光 中性笔 K35 0.5mm', brand: '晨光', categoryId: 69, price: 2.50, subtitle: '国民文具，顺滑好写之选' },
          { name: '得力 中性笔 S01 0.5mm', brand: '得力', categoryId: 69, price: 1.90, subtitle: '办公必备，书写流畅之选' },
          { name: '齐心 中性笔 GP306 0.5mm', brand: '齐心', categoryId: 69, price: 2.20, subtitle: '顺滑速干，办公好笔之选' },
          { name: '广博 中性笔 0.5mm', brand: '广博', categoryId: 69, price: 2.00, subtitle: '书写顺滑，实惠耐用之选' },
          { name: '白雪 中性笔 直液式 0.5mm', brand: '白雪', categoryId: 69, price: 3.50, subtitle: '直液式设计，出墨流畅' },
          { name: '晨光 活页笔记本 B5', brand: '晨光', categoryId: 70, price: 25.90, subtitle: '活页可拆，灵活记录之选' },
          { name: '九口山 原创笔记本', brand: '九口山', categoryId: 70, price: 45.00, subtitle: '原创设计，文艺手账之选' },
          { name: '灯塔 笔记本 A5', brand: '灯塔', categoryId: 70, price: 158.00, subtitle: '德国品牌，经典笔记本' },
          { name: '金万年 康奈尔笔记本', brand: '金万年', categoryId: 70, price: 15.90, subtitle: '康奈尔版式，高效学习' },
          { name: '广博 软抄本 A5', brand: '广博', categoryId: 70, price: 3.50, subtitle: '软抄本，轻便实惠之选' },
          { name: '齐心 线圈笔记本 A5', brand: '齐心', categoryId: 70, price: 9.90, subtitle: '线圈装订，翻页顺畅之选' }
        ]
      }
    ]
  },
  {
    topCategoryId: 71,
    topCategoryName: '汽车用品',
    stores: [
      {
        name: '汽车用品旗舰店',
        description: '汽车用品精选，出行更安心',
        products: [
          { name: '盯盯拍 MINI5 行车记录仪', brand: '盯盯拍', categoryId: 73, price: 599.00, subtitle: '4K 高清，夜视增强' },
          { name: '70迈 A810 行车记录仪', brand: '70迈', categoryId: 73, price: 499.00, subtitle: '4K 超清，智能语音' },
          { name: '360 G900 行车记录仪', brand: '360', categoryId: 73, price: 699.00, subtitle: '4K 高清，ADAS 辅助' },
          { name: '海康威视 C6 行车记录仪', brand: '海康威视', categoryId: 73, price: 399.00, subtitle: '高清夜视，停车监控之选' },
          { name: '凌度 4K 行车记录仪', brand: '凌度', categoryId: 73, price: 329.00, subtitle: '4K 超清，广角夜视' },
          { name: '倍思 65W 车载充电器', brand: '倍思', categoryId: 74, price: 89.00, subtitle: '65W 快充，双口输出' },
          { name: '绿联 45W 双口车充', brand: '绿联', categoryId: 74, price: 59.00, subtitle: '双口快充，智能分配之选' },
          { name: '安克 40W 车载充电器', brand: '安克', categoryId: 74, price: 99.00, subtitle: '氮化镓快充，小巧便携' },
          { name: '小米 100W 车载充电器', brand: '小米', categoryId: 74, price: 129.00, subtitle: '100W 快充，双口输出' },
          { name: '华为 66W 车载充电器', brand: '华为', categoryId: 74, price: 169.00, subtitle: '66W 超级快充，安全保护' },
          { name: '倍思 磁吸车载支架', brand: '倍思', categoryId: 77, price: 69.00, subtitle: '磁吸稳固，单手取放之选' },
          { name: '绿联 出风口手机支架', brand: '绿联', categoryId: 77, price: 39.00, subtitle: '出风口卡扣，稳固不挡视线' }
        ]
      },
      {
        name: '车载电子专营店',
        description: '车载电子好物，智能出行体验',
        products: [
          { name: '小米米家行车记录仪 2', brand: '小米', categoryId: 73, price: 349.00, subtitle: '2K 高清，智能互联' },
          { name: '惠普 F960X 行车记录仪', brand: '惠普', categoryId: 73, price: 459.00, subtitle: '高清夜视，广角拍摄之选' },
          { name: '纽曼 双镜头行车记录仪', brand: '纽曼', categoryId: 73, price: 299.00, subtitle: '前后双录，倒车影像之选' },
          { name: '任我游 4K 行车记录仪', brand: '任我游', categoryId: 73, price: 379.00, subtitle: '4K 超清，语音控制' },
          { name: '品胜 30W 车载充电器', brand: '品胜', categoryId: 74, price: 39.00, subtitle: '30W 快充，双口输出' },
          { name: '罗马仕 45W 车充', brand: '罗马仕', categoryId: 74, price: 49.00, subtitle: '45W 快充，智能识别' },
          { name: '摩米士 30W 车载充电器', brand: '摩米士', categoryId: 74, price: 69.00, subtitle: '30W 快充，小巧精致' },
          { name: '图拉斯 45W 车充', brand: '图拉斯', categoryId: 74, price: 79.00, subtitle: '45W 快充，双口输出' },
          { name: '摩米士 磁吸手机支架', brand: '摩米士', categoryId: 77, price: 89.00, subtitle: '磁吸稳固，360 度旋转' },
          { name: '图拉斯 车载手机支架', brand: '图拉斯', categoryId: 77, price: 79.00, subtitle: '稳固防抖，单手操作之选' },
          { name: '亿色 重力手机支架', brand: '亿色', categoryId: 77, price: 29.00, subtitle: '重力联动，稳固耐用之选' },
          { name: '洛克 车载手机支架', brand: '洛克', categoryId: 77, price: 35.00, subtitle: '出风口支架，稳固便捷' }
        ]
      },
      {
        name: '车品养护生活馆',
        description: '爱车养护用品，让驾驶更从容',
        products: [
          { name: '龟牌 玻璃水 -25℃ 2L', brand: '龟牌', categoryId: 76, price: 29.90, subtitle: '强效去污，冬季防冻之选' },
          { name: '3M 玻璃水 -30℃ 2L', brand: '3M', categoryId: 76, price: 39.90, subtitle: '清洁去污，低温防冻之选' },
          { name: '蓝星 玻璃水 -35℃ 2L', brand: '蓝星', categoryId: 76, price: 25.90, subtitle: '防冻清洁，四季通用之选' },
          { name: '车仆 玻璃水 0℃ 2L', brand: '车仆', categoryId: 76, price: 19.90, subtitle: '去污防眩，清晰视野之选' },
          { name: '保赐利 玻璃水 -20℃ 2L', brand: '保赐利', categoryId: 76, price: 22.90, subtitle: '清洁去污，低温防冻之选' },
          { name: '固特威 玻璃水 -25℃ 2L', brand: '固特威', categoryId: 76, price: 24.90, subtitle: '强效清洁，防冻保护之选' },
          { name: '索纳克斯 玻璃水 -30℃ 2L', brand: '索纳克斯', categoryId: 76, price: 45.90, subtitle: '德国品牌，清洁防冻之选' },
          { name: '长城 玻璃水 -25℃ 2L', brand: '长城', categoryId: 76, price: 21.90, subtitle: '去污清洁，冬季防冻之选' },
          { name: '卡士德 玻璃水 -40℃ 2L', brand: '卡士德', categoryId: 76, price: 35.90, subtitle: '极寒防冻，强效清洁之选' },
          { name: '毕亚兹 出风口支架', brand: '毕亚兹', categoryId: 77, price: 25.00, subtitle: '出风口卡扣，稳固不晃' },
          { name: '尼绅 磁吸车载支架', brand: '尼绅', categoryId: 77, price: 59.00, subtitle: '磁吸牢固，旋转调节之选' },
          { name: '锐舞 车载手机支架', brand: '锐舞', categoryId: 77, price: 49.00, subtitle: '稳固防抖，单手取放之选' }
        ]
      }
    ]
  },
  {
    topCategoryId: 78,
    topCategoryName: '宠物用品',
    stores: [
      {
        name: '宠物生活旗舰店',
        description: '宠物主粮用品，科学喂养爱宠',
        products: [
          { name: '皇家 室内成猫粮 2kg', brand: '皇家', categoryId: 80, price: 189.00, subtitle: '室内成猫配方，营养均衡' },
          { name: '渴望 六种鱼猫粮 1.8kg', brand: '渴望', categoryId: 80, price: 359.00, subtitle: '高蛋白无谷，加拿大进口' },
          { name: '爱肯拿 农场盛宴猫粮 1.8kg', brand: '爱肯拿', categoryId: 80, price: 299.00, subtitle: '农场鲜肉配方，营养丰富' },
          { name: '素力高 金素猫粮 1.8kg', brand: '素力高', categoryId: 80, price: 259.00, subtitle: '高蛋白配方，呵护肠胃' },
          { name: '皇家 小型犬成犬粮 2kg', brand: '皇家', categoryId: 81, price: 179.00, subtitle: '小型犬专用，营养均衡' },
          { name: '冠能 中型犬成犬粮 2.5kg', brand: '冠能', categoryId: 81, price: 229.00, subtitle: '中型犬配方，强健体魄' },
          { name: '渴望 原味狗粮 2kg', brand: '渴望', categoryId: 81, price: 329.00, subtitle: '高肉含量，加拿大进口' },
          { name: '比瑞吉 天然狗粮 2kg', brand: '比瑞吉', categoryId: 81, price: 139.00, subtitle: '天然食材，营养均衡之选' },
          { name: '洁客 豆腐猫砂 6L', brand: '洁客', categoryId: 83, price: 39.90, subtitle: '豆腐猫砂，结团迅速之选' },
          { name: '皮蛋 混合猫砂 6L', brand: '皮蛋', categoryId: 83, price: 49.90, subtitle: '混合猫砂，强力除臭之选' },
          { name: '小佩 智能饮水机 2', brand: '小佩', categoryId: 84, price: 269.00, subtitle: '智能循环，静音过滤之选' },
          { name: '霍曼 智能饮水机', brand: '霍曼', categoryId: 84, price: 239.00, subtitle: '智能过滤，静音循环之选' }
        ]
      },
      {
        name: '猫粮优选专营店',
        description: '猫咪主粮精选，营养呵护健康',
        products: [
          { name: '网易严选 全价猫粮 1.8kg', brand: '网易严选', categoryId: 80, price: 129.00, subtitle: '全价猫粮，营养均衡之选' },
          { name: '麦富迪 弗列加特猫粮 1.5kg', brand: '麦富迪', categoryId: 80, price: 169.00, subtitle: '高肉含量，营养丰富之选' },
          { name: '卫仕 全价冻干猫粮 1.5kg', brand: '卫仕', categoryId: 80, price: 139.00, subtitle: '冻干双拼，营养美味之选' },
          { name: '高爷家 全价猫粮 1.5kg', brand: '高爷家', categoryId: 80, price: 99.00, subtitle: '高肉配方，实惠好粮之选' },
          { name: '伯纳天纯 生鲜猫粮 2kg', brand: '伯纳天纯', categoryId: 80, price: 159.00, subtitle: '生鲜配方，营养均衡之选' },
          { name: '耐威克 膨润土猫砂 10kg', brand: '耐威克', categoryId: 83, price: 29.90, subtitle: '膨润土猫砂，结团快速' },
          { name: '里兜 豆腐猫砂 6L', brand: '里兜', categoryId: 83, price: 59.90, subtitle: '豆腐猫砂，除臭结团之选' },
          { name: '网易严选 豆腐猫砂 6L', brand: '网易严选', categoryId: 83, price: 35.90, subtitle: '豆腐猫砂，强力除臭之选' },
          { name: '派可为 混合猫砂 6L', brand: '派可为', categoryId: 83, price: 32.90, subtitle: '混合猫砂，结团除臭之选' },
          { name: '小佩 豆腐猫砂 6L', brand: '小佩', categoryId: 83, price: 45.90, subtitle: '豆腐猫砂，快速结团之选' },
          { name: '小米米家宠物饮水机', brand: '小米', categoryId: 84, price: 199.00, subtitle: '智能循环，静音过滤之选' },
          { name: '有品 宠物饮水机', brand: '有品', categoryId: 84, price: 149.00, subtitle: '循环过滤，静音饮水之选' }
        ]
      },
      {
        name: '爱宠用品生活馆',
        description: '猫狗用品集合，陪伴毛孩子成长',
        products: [
          { name: '麦富迪 双拼狗粮 2kg', brand: '麦富迪', categoryId: 81, price: 89.00, subtitle: '双拼狗粮，营养美味之选' },
          { name: '宝路 成犬狗粮 3kg', brand: '宝路', categoryId: 81, price: 79.00, subtitle: '成犬配方，营养均衡之选' },
          { name: '疯狂小狗 小型犬狗粮 2kg', brand: '疯狂小狗', categoryId: 81, price: 69.00, subtitle: '小型犬专用，营养美味' },
          { name: '耐威克 泰迪专用狗粮 2kg', brand: '耐威克', categoryId: 81, price: 109.00, subtitle: '泰迪专用，美毛护色之选' },
          { name: '伯纳天纯 无谷狗粮 2kg', brand: '伯纳天纯', categoryId: 81, price: 149.00, subtitle: '无谷配方，营养均衡之选' },
          { name: '洁珊 膨润土猫砂 10kg', brand: '洁珊', categoryId: 83, price: 34.90, subtitle: '膨润土猫砂，结团快速' },
          { name: '猫森林 混合猫砂 6L', brand: '猫森林', categoryId: 83, price: 36.90, subtitle: '混合猫砂，除臭结团之选' },
          { name: 'Catlink 智能饮水机', brand: 'Catlink', categoryId: 84, price: 299.00, subtitle: '智能循环，静音过滤之选' },
          { name: '鸟语花香 宠物饮水机', brand: '鸟语花香', categoryId: 84, price: 159.00, subtitle: '循环过滤，静音设计之选' },
          { name: '小甜橙 猫咪饮水机', brand: '小甜橙', categoryId: 84, price: 129.00, subtitle: '循环过滤，猫咪爱喝之选' },
          { name: '嬉皮狗 宠物饮水机', brand: '嬉皮狗', categoryId: 84, price: 139.00, subtitle: '静音循环，过滤净水之选' },
          { name: '福丸 宠物饮水机', brand: '福丸', categoryId: 84, price: 189.00, subtitle: '智能循环，静音过滤之选' }
        ]
      }
    ]
  },
  {
    topCategoryId: 85,
    topCategoryName: '珠宝配饰',
    stores: [
      {
        name: '珠宝旗舰店',
        description: '品牌珠宝银饰，见证每个重要时刻',
        products: [
          { name: '周大福 足银蝴蝶项链', brand: '周大福', categoryId: 87, price: 399.00, subtitle: '足银材质，蝴蝶造型之选' },
          { name: '周生生 银项链 四叶草', brand: '周生生', categoryId: 87, price: 459.00, subtitle: '四叶草造型，幸运寓意' },
          { name: '老凤祥 925 银项链', brand: '老凤祥', categoryId: 87, price: 359.00, subtitle: '925 银材质，经典百搭' },
          { name: '施华洛世奇 银天鹅项链', brand: '施华洛世奇', categoryId: 87, price: 899.00, subtitle: '经典天鹅造型，闪耀水晶' },
          { name: '潘多拉 银质项链', brand: '潘多拉', categoryId: 87, price: 699.00, subtitle: '银质工艺，可搭配吊坠' },
          { name: 'APM Monaco 银项链', brand: 'APM Monaco', categoryId: 87, price: 899.00, subtitle: '摩纳哥品牌，时尚银饰' },
          { name: '潮宏基 银项链', brand: '潮宏基', categoryId: 87, price: 329.00, subtitle: '足银材质，精致百搭之选' },
          { name: '六福珠宝 银项链', brand: '六福珠宝', categoryId: 87, price: 389.00, subtitle: '足银工艺，经典款式之选' },
          { name: '中国黄金 足银项链', brand: '中国黄金', categoryId: 87, price: 299.00, subtitle: '足银材质，国货品质之选' },
          { name: '周大福 足银手链', brand: '周大福', categoryId: 90, price: 299.00, subtitle: '足银材质，简约百搭之选' },
          { name: '周生生 银手链', brand: '周生生', categoryId: 90, price: 359.00, subtitle: '925 银材质，精致工艺' },
          { name: '老凤祥 925 银手链', brand: '老凤祥', categoryId: 90, price: 269.00, subtitle: '925 银材质，经典款式' }
        ]
      },
      {
        name: '珍珠饰品专营店',
        description: '珍珠饰品精选，温润优雅气质',
        products: [
          { name: '京润珍珠 淡水珍珠项链', brand: '京润珍珠', categoryId: 88, price: 399.00, subtitle: '淡水珍珠，光泽温润之选' },
          { name: '阮仕珍珠 淡水珍珠项链', brand: '阮仕珍珠', categoryId: 88, price: 699.00, subtitle: '淡水珍珠，莹润光泽之选' },
          { name: '海润珍珠 珍珠项链', brand: '海润珍珠', categoryId: 88, price: 599.00, subtitle: '海水珍珠，光泽饱满之选' },
          { name: '千足珍珠 淡水珍珠项链', brand: '千足珍珠', categoryId: 88, price: 499.00, subtitle: '淡水珍珠，圆润光泽之选' },
          { name: '周大福 珍珠项链', brand: '周大福', categoryId: 88, price: 999.00, subtitle: '品牌珍珠，优雅气质之选' },
          { name: '六福珠宝 淡水珍珠项链', brand: '六福珠宝', categoryId: 88, price: 899.00, subtitle: '淡水珍珠，莹润优雅之选' },
          { name: '华姿 珍珠项链', brand: '华姿', categoryId: 88, price: 359.00, subtitle: '淡水珍珠，温润百搭之选' },
          { name: '南珠宫 海水珍珠项链', brand: '南珠宫', categoryId: 88, price: 1599.00, subtitle: '海水珍珠，南珠品质之选' },
          { name: '天使之泪 珍珠项链', brand: '天使之泪', categoryId: 88, price: 459.00, subtitle: '淡水珍珠，光泽柔和之选' },
          { name: '京润珍珠 淡水珍珠手链', brand: '京润珍珠', categoryId: 91, price: 299.00, subtitle: '淡水珍珠，温润优雅之选' },
          { name: '阮仕珍珠 珍珠手链', brand: '阮仕珍珠', categoryId: 91, price: 499.00, subtitle: '淡水珍珠，莹润光泽之选' },
          { name: '海润珍珠 珍珠手链', brand: '海润珍珠', categoryId: 91, price: 399.00, subtitle: '淡水珍珠，光泽饱满之选' }
        ]
      },
      {
        name: '饰品精选生活馆',
        description: '银饰珍珠好物，日常搭配首选',
        products: [
          { name: '施华洛世奇 银手链', brand: '施华洛世奇', categoryId: 90, price: 799.00, subtitle: '闪耀水晶，时尚百搭之选' },
          { name: '潘多拉 银手链', brand: '潘多拉', categoryId: 90, price: 599.00, subtitle: '银质手链，可搭配串饰' },
          { name: 'APM Monaco 银手链', brand: 'APM Monaco', categoryId: 90, price: 699.00, subtitle: '摩纳哥品牌，时尚银饰' },
          { name: '潮宏基 银手链', brand: '潮宏基', categoryId: 90, price: 259.00, subtitle: '足银材质，精致百搭之选' },
          { name: '六福珠宝 银手链', brand: '六福珠宝', categoryId: 90, price: 329.00, subtitle: '足银工艺，经典款式之选' },
          { name: '中国黄金 足银手链', brand: '中国黄金', categoryId: 90, price: 239.00, subtitle: '足银材质，国货品质之选' },
          { name: '千足珍珠 珍珠手链', brand: '千足珍珠', categoryId: 91, price: 349.00, subtitle: '淡水珍珠，圆润光泽之选' },
          { name: '周大福 珍珠手链', brand: '周大福', categoryId: 91, price: 699.00, subtitle: '品牌珍珠，优雅气质之选' },
          { name: '六福珠宝 珍珠手链', brand: '六福珠宝', categoryId: 91, price: 599.00, subtitle: '淡水珍珠，莹润优雅之选' },
          { name: '华姿 珍珠手链', brand: '华姿', categoryId: 91, price: 259.00, subtitle: '淡水珍珠，温润百搭之选' },
          { name: '南珠宫 海水珍珠手链', brand: '南珠宫', categoryId: 91, price: 999.00, subtitle: '海水珍珠，南珠品质之选' },
          { name: '天使之泪 珍珠手链', brand: '天使之泪', categoryId: 91, price: 329.00, subtitle: '淡水珍珠，光泽柔和之选' }
        ]
      }
    ]
  }
];
